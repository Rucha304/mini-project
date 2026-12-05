package com.buildsync.controller;

import com.buildsync.database.DBConnection;
import com.buildsync.filter.AuthFilter;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import org.mindrot.jbcrypt.BCrypt;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import java.io.BufferedReader;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@WebServlet("/users-data")
public class UserServlet extends HttpServlet {

    private static final Set<String> ALLOWED_ROLES = Set.of(
            "Admin",
            "Manager",
            "Design Engineer",
            "Project Engineer",
            "Purchase Staff",
            "Accounts Staff"
    );

    private static final Set<String> ALLOWED_STATUSES = Set.of("Active", "Inactive");

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern PHONE_PATTERN =
            Pattern.compile("^[+]?[0-9\\s\\-()]{7,20}$");

    private final Gson gson = new Gson();

    private boolean isLoggedIn(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session != null && session.getAttribute("userId") != null;
    }

    private int getCurrentUserId(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return ((Number) session.getAttribute("userId")).intValue();
    }

    private void sendJsonMessage(HttpServletResponse response,
                                 int status,
                                 boolean success,
                                 String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("success", success);
        payload.put("message", message);
        response.getWriter().write(gson.toJson(payload));
    }

    private JsonObject readJsonBody(HttpServletRequest request) throws IOException {
        StringBuilder body = new StringBuilder();
        try (BufferedReader reader = request.getReader()) {
            String line;
            while ((line = reader.readLine()) != null) {
                body.append(line);
            }
        }
        String raw = body.toString().trim();
        if (raw.isEmpty()) {
            return null;
        }
        JsonElement parsed = JsonParser.parseString(raw);
        if (!parsed.isJsonObject()) {
            return null;
        }
        return parsed.getAsJsonObject();
    }

    private String getString(JsonObject data, String key) {
        if (!data.has(key) || data.get(key).isJsonNull()) {
            return "";
        }
        return data.get(key).getAsString().trim();
    }

    private String getRawString(JsonObject data, String key) {
        if (!data.has(key) || data.get(key).isJsonNull()) {
            return "";
        }
        return data.get(key).getAsString();
    }

    private int parsePositiveInt(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return -1;
        }
        try {
            int val = Integer.parseInt(raw.trim());
            return val > 0 ? val : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private Map<String, Object> mapSafeUserRow(ResultSet rs, int currentUserId) throws SQLException {
        int id = rs.getInt("user_id");
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("userId", id);
        user.put("fullName", rs.getString("full_name"));
        user.put("email", rs.getString("email"));
        user.put("role", rs.getString("role"));
        user.put("phone", rs.getString("phone") == null ? "" : rs.getString("phone"));
        user.put("status", rs.getString("status"));
        Timestamp createdAt = rs.getTimestamp("created_at");
        user.put("createdAt", createdAt == null ? "" : createdAt.toString());
        user.put("isCurrentUser", id == currentUserId);
        return user;
    }

    private int countOtherActiveAdmins(Connection con, int excludeUserId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM users WHERE role = 'Admin' AND status = 'Active' AND user_id <> ?";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, excludeUserId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    private String validateFields(String fullName, String email, String role, String phone, String status) {
        if (fullName.isBlank()) {
            return "Full name is required.";
        }
        if (fullName.length() > 100) {
            return "Full name must not exceed 100 characters.";
        }
        if (email.isBlank() || email.length() > 150 || !EMAIL_PATTERN.matcher(email).matches()) {
            return "Please enter a valid email address.";
        }
        if (!ALLOWED_ROLES.contains(role)) {
            return "Please select a valid user role.";
        }
        if (!phone.isBlank() && (phone.length() > 20 || !PHONE_PATTERN.matcher(phone).matches())) {
            return "Please enter a valid phone number (7-20 digits/characters).";
        }
        if (!ALLOWED_STATUSES.contains(status)) {
            return "Invalid account status.";
        }
        return null;
    }

    @Override
    protected void doGet(HttpServletRequest request,
                         HttpServletResponse response)
            throws ServletException, IOException {

        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        if (!isLoggedIn(request)) {
            sendJsonMessage(response, 401, false, "Please log in first.");
            return;
        }

        int currentUserId = getCurrentUserId(request);

        if ("true".equalsIgnoreCase(request.getParameter("me"))) {
            getUserById(currentUserId, currentUserId, response);
            return;
        }

        String idParam = request.getParameter("id");
        if (idParam != null && !idParam.trim().isEmpty()) {
            int userId = parsePositiveInt(idParam);
            if (userId <= 0) {
                sendJsonMessage(response, 400, false, "Invalid user ID.");
                return;
            }
            getUserById(userId, currentUserId, response);
            return;
        }

        getAllUsers(currentUserId, response);
    }

    private void getAllUsers(int currentUserId, HttpServletResponse response) throws IOException {
        String sql =
                "SELECT user_id, full_name, email, role, phone, status, created_at " +
                "FROM users ORDER BY user_id ASC";

        List<Map<String, Object>> users = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                users.add(mapSafeUserRow(rs, currentUserId));
            }
            response.getWriter().write(gson.toJson(users));
        } catch (SQLException e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not retrieve users.");
        }
    }

    private void getUserById(int userId, int currentUserId, HttpServletResponse response) throws IOException {
        String sql =
                "SELECT user_id, full_name, email, role, phone, status, created_at " +
                "FROM users WHERE user_id = ?";

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    sendJsonMessage(response, 404, false, "User not found.");
                    return;
                }
                response.getWriter().write(gson.toJson(mapSafeUserRow(rs, currentUserId)));
            }
        } catch (SQLException e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not retrieve user details.");
        }
    }

    @Override
    protected void doPost(HttpServletRequest request,
                          HttpServletResponse response)
            throws ServletException, IOException {

        request.setCharacterEncoding("UTF-8");
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        if (!isLoggedIn(request)) {
            sendJsonMessage(response, 401, false, "Please log in first.");
            return;
        }

        try {
            JsonObject data = readJsonBody(request);
            if (data == null) {
                sendJsonMessage(response, 400, false, "Invalid request data.");
                return;
            }

            String fullName = getString(data, "fullName");
            String email = getString(data, "email");
            String password = getRawString(data, "password");
            String role = getString(data, "role");
            String phone = getString(data, "phone");
            String status = getString(data, "status");
            if (status.isBlank()) {
                status = "Active";
            }

            String validationError = validateFields(fullName, email, role, phone, status);
            if (validationError != null) {
                sendJsonMessage(response, 400, false, validationError);
                return;
            }

            if (password.length() < 6) {
                sendJsonMessage(response, 400, false, "Password must be at least 6 characters long.");
                return;
            }

            String passwordHash = BCrypt.hashpw(password, BCrypt.gensalt(12));

            String sql =
                    "INSERT INTO users (full_name, email, password_hash, role, phone, status) " +
                    "VALUES (?, ?, ?, ?, ?, ?)";

            int userId = 0;
            try (Connection con = DBConnection.getConnection();
                 PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, fullName);
                ps.setString(2, email);
                ps.setString(3, passwordHash);
                ps.setString(4, role);
                ps.setString(5, phone.isBlank() ? null : phone);
                ps.setString(6, status);
                ps.executeUpdate();

                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        userId = keys.getInt(1);
                    }
                }
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("success", true);
            result.put("userId", userId);
            result.put("message", "User created successfully.");

            response.setStatus(201);
            response.getWriter().write(gson.toJson(result));

        } catch (SQLIntegrityConstraintViolationException e) {
            sendJsonMessage(response, 409, false, "A user with this email address already exists.");
        } catch (JsonParseException | IllegalStateException e) {
            sendJsonMessage(response, 400, false, "Invalid JSON request payload.");
        } catch (SQLException e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not create user.");
        }
    }

    @Override
    protected void doPut(HttpServletRequest request,
                         HttpServletResponse response)
            throws ServletException, IOException {

        request.setCharacterEncoding("UTF-8");
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        if (!isLoggedIn(request)) {
            sendJsonMessage(response, 401, false, "Please log in first.");
            return;
        }

        int currentUserId = getCurrentUserId(request);

        try {
            JsonObject data = readJsonBody(request);
            if (data == null) {
                sendJsonMessage(response, 400, false, "Invalid request data.");
                return;
            }

            int userId = parsePositiveInt(getString(data, "userId"));
            if (userId <= 0) {
                userId = parsePositiveInt(request.getParameter("id"));
            }
            if (userId <= 0) {
                sendJsonMessage(response, 400, false, "Valid user ID is required.");
                return;
            }

            boolean isStatusOnly = !data.has("fullName") && !data.has("email") && data.has("status");

            try (Connection con = DBConnection.getConnection()) {
                String existingRole;
                String existingStatus;
                try (PreparedStatement ps = con.prepareStatement(
                        "SELECT role, status FROM users WHERE user_id = ?")) {
                    ps.setInt(1, userId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            sendJsonMessage(response, 404, false, "User not found.");
                            return;
                        }
                        existingRole = rs.getString("role");
                        existingStatus = rs.getString("status");
                    }
                }

                if (isStatusOnly) {
                    String nextStatus = getString(data, "status");
                    if (!ALLOWED_STATUSES.contains(nextStatus)) {
                        sendJsonMessage(response, 400, false, "Invalid account status.");
                        return;
                    }
                    if (userId == currentUserId && "Inactive".equals(nextStatus)) {
                        sendJsonMessage(response, 400, false,
                                "You cannot deactivate your own currently logged-in account.");
                        return;
                    }
                    if ("Admin".equals(existingRole) && "Active".equals(existingStatus)
                            && "Inactive".equals(nextStatus)
                            && countOtherActiveAdmins(con, userId) == 0) {
                        sendJsonMessage(response, 409, false,
                                "Cannot deactivate the last active Admin account.");
                        return;
                    }

                    try (PreparedStatement ps = con.prepareStatement(
                            "UPDATE users SET status = ? WHERE user_id = ?")) {
                        ps.setString(1, nextStatus);
                        ps.setInt(2, userId);
                        ps.executeUpdate();
                    }

                    if ("Inactive".equals(nextStatus)) {
                        AuthFilter.revokeUserSessions(userId);
                    }

                    Map<String, Object> result = new LinkedHashMap<>();
                    result.put("success", true);
                    result.put("userId", userId);
                    result.put("status", nextStatus);
                    result.put("message", "User status updated to " + nextStatus + ".");
                    response.setStatus(200);
                    response.getWriter().write(gson.toJson(result));
                    return;
                }

                String fullName = getString(data, "fullName");
                String email = getString(data, "email");
                String role = getString(data, "role");
                String phone = getString(data, "phone");
                String status = getString(data, "status");
                String newPassword = getRawString(data, "password");

                String validationError = validateFields(fullName, email, role, phone, status);
                if (validationError != null) {
                    sendJsonMessage(response, 400, false, validationError);
                    return;
                }

                if (!newPassword.isEmpty() && newPassword.length() < 6) {
                    sendJsonMessage(response, 400, false, "New password must be at least 6 characters long.");
                    return;
                }

                if (userId == currentUserId && "Inactive".equals(status)) {
                    sendJsonMessage(response, 400, false,
                            "You cannot deactivate your own currently logged-in account.");
                    return;
                }

                boolean removingLastActiveAdmin = "Admin".equals(existingRole)
                        && "Active".equals(existingStatus)
                        && (!"Admin".equals(role) || !"Active".equals(status));
                if (removingLastActiveAdmin && countOtherActiveAdmins(con, userId) == 0) {
                    sendJsonMessage(response, 409, false,
                            "Cannot deactivate or change the role of the last active Admin account.");
                    return;
                }

                if (!newPassword.isEmpty()) {
                    String hashed = BCrypt.hashpw(newPassword, BCrypt.gensalt(12));
                    String sql =
                            "UPDATE users SET full_name = ?, email = ?, password_hash = ?, " +
                            "role = ?, phone = ?, status = ? WHERE user_id = ?";
                    try (PreparedStatement ps = con.prepareStatement(sql)) {
                        ps.setString(1, fullName);
                        ps.setString(2, email);
                        ps.setString(3, hashed);
                        ps.setString(4, role);
                        ps.setString(5, phone.isBlank() ? null : phone);
                        ps.setString(6, status);
                        ps.setInt(7, userId);
                        ps.executeUpdate();
                    }
                } else {
                    String sql =
                            "UPDATE users SET full_name = ?, email = ?, role = ?, phone = ?, status = ? " +
                            "WHERE user_id = ?";
                    try (PreparedStatement ps = con.prepareStatement(sql)) {
                        ps.setString(1, fullName);
                        ps.setString(2, email);
                        ps.setString(3, role);
                        ps.setString(4, phone.isBlank() ? null : phone);
                        ps.setString(5, status);
                        ps.setInt(6, userId);
                        ps.executeUpdate();
                    }
                }

                if ("Inactive".equals(status)) {
                    AuthFilter.revokeUserSessions(userId);
                }

                if (userId == currentUserId) {
                    HttpSession session = request.getSession(false);
                    if (session != null) {
                        session.setAttribute("fullName", fullName);
                        session.setAttribute("role", role);
                    }
                }
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("success", true);
            result.put("userId", userId);
            result.put("message", "User updated successfully.");
            response.setStatus(200);
            response.getWriter().write(gson.toJson(result));

        } catch (SQLIntegrityConstraintViolationException e) {
            sendJsonMessage(response, 409, false, "A user with this email address already exists.");
        } catch (JsonParseException | IllegalStateException e) {
            sendJsonMessage(response, 400, false, "Invalid JSON request payload.");
        } catch (SQLException e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not update user.");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest request,
                            HttpServletResponse response)
            throws ServletException, IOException {

        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        if (!isLoggedIn(request)) {
            sendJsonMessage(response, 401, false, "Please log in first.");
            return;
        }

        int currentUserId = getCurrentUserId(request);
        int userId = parsePositiveInt(request.getParameter("id"));
        if (userId <= 0) {
            sendJsonMessage(response, 400, false, "Valid user ID is required.");
            return;
        }

        if (userId == currentUserId) {
            sendJsonMessage(response, 400, false,
                    "You cannot delete your own currently logged-in account.");
            return;
        }

        try (Connection con = DBConnection.getConnection()) {
            String role;
            String status;
            try (PreparedStatement ps = con.prepareStatement(
                    "SELECT role, status FROM users WHERE user_id = ?")) {
                ps.setInt(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        sendJsonMessage(response, 404, false, "User not found.");
                        return;
                    }
                    role = rs.getString("role");
                    status = rs.getString("status");
                }
            }

            if ("Admin".equals(role) && "Active".equals(status)
                    && countOtherActiveAdmins(con, userId) == 0) {
                sendJsonMessage(response, 409, false,
                        "Cannot delete the last active Admin account.");
                return;
            }

            int refs = countRefs(con, "SELECT COUNT(*) FROM projects WHERE manager_id = ?", userId)
                    + countRefs(con, "SELECT COUNT(*) FROM estimates WHERE prepared_by = ?", userId)
                    + countRefs(con, "SELECT COUNT(*) FROM invoices WHERE created_by = ?", userId)
                    + countRefs(con, "SELECT COUNT(*) FROM payments WHERE recorded_by = ?", userId)
                    + countRefs(con, "SELECT COUNT(*) FROM designs WHERE submitted_by = ? OR reviewed_by = ?", userId, userId);

            if (refs > 0) {
                sendJsonMessage(response, 409, false,
                        "Cannot delete this user because they are referenced by existing ERP records. Deactivate the account instead.");
                return;
            }

            try (PreparedStatement ps = con.prepareStatement("DELETE FROM users WHERE user_id = ?")) {
                ps.setInt(1, userId);
                ps.executeUpdate();
            }

            AuthFilter.revokeUserSessions(userId);

            sendJsonMessage(response, 200, true, "User deleted successfully.");

        } catch (SQLIntegrityConstraintViolationException e) {
            sendJsonMessage(response, 409, false,
                    "Cannot delete this user because they are linked to existing records. Deactivate the account instead.");
        } catch (SQLException e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not delete user.");
        }
    }

    private int countRefs(Connection con, String sql, int... ids) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < ids.length; i++) {
                ps.setInt(i + 1, ids[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }
}
