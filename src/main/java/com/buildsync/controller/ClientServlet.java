package com.buildsync.controller;

import com.buildsync.database.DBConnection;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import java.io.BufferedReader;
import java.io.IOException;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@WebServlet("/clients-data")
public class ClientServlet extends HttpServlet {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern PHONE_PATTERN =
            Pattern.compile("^[+]?[0-9\\s\\-()]{7,20}$");

    private final Gson gson = new Gson();

    private boolean isLoggedIn(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session != null && session.getAttribute("userId") != null;
    }

    private void sendJsonMessage(HttpServletResponse response,
                                 int status,
                                 boolean success,
                                 String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        Map<String, Object> payload = new HashMap<>();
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

    private int getPositiveInt(JsonObject data, String key, String queryParam) {
        if (data != null && data.has(key) && !data.get(key).isJsonNull()) {
            try {
                String text = data.get(key).getAsString().trim();
                if (!text.isEmpty()) {
                    return Integer.parseInt(text);
                }
            } catch (Exception e) {
                return -1;
            }
        }
        if (queryParam != null && !queryParam.trim().isEmpty()) {
            try {
                return Integer.parseInt(queryParam.trim());
            } catch (NumberFormatException e) {
                return -1;
            }
        }
        return -1;
    }

    private String validateClientFields(String name, String email, String phone) {
        if (name.isBlank()) {
            return "Client name is required.";
        }
        if (name.length() > 150) {
            return "Client name must not exceed 150 characters.";
        }
        if (!email.isBlank()) {
            if (email.length() > 150 || !EMAIL_PATTERN.matcher(email).matches()) {
                return "Please enter a valid email address.";
            }
        }
        if (!phone.isBlank()) {
            if (phone.length() > 20 || !PHONE_PATTERN.matcher(phone).matches()) {
                return "Please enter a valid phone number (7-20 digits/characters).";
            }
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

        String idParam = request.getParameter("id");
        if (idParam != null && !idParam.trim().isEmpty()) {
            int clientId;
            try {
                clientId = Integer.parseInt(idParam.trim());
            } catch (NumberFormatException e) {
                sendJsonMessage(response, 400, false, "Invalid client ID.");
                return;
            }
            if (clientId <= 0) {
                sendJsonMessage(response, 400, false, "Invalid client ID.");
                return;
            }
            getClientById(clientId, response);
            return;
        }

        getAllClients(response);
    }

    private void getAllClients(HttpServletResponse response) throws IOException {
        String sql =
                "SELECT c.client_id, c.client_name, c.email, c.phone, c.address, " +
                "c.created_at, COUNT(p.project_id) AS project_count " +
                "FROM clients c " +
                "LEFT JOIN projects p ON p.client_id = c.client_id " +
                "GROUP BY c.client_id, c.client_name, c.email, c.phone, c.address, c.created_at " +
                "ORDER BY c.client_name ASC, c.client_id ASC";

        List<Map<String, Object>> clients = new ArrayList<>();

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                clients.add(mapClientRow(rs));
            }

            response.getWriter().write(gson.toJson(clients));

        } catch (SQLException e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not retrieve clients.");
        }
    }

    private void getClientById(int clientId, HttpServletResponse response) throws IOException {
        String clientSql =
                "SELECT c.client_id, c.client_name, c.email, c.phone, c.address, " +
                "c.created_at, COUNT(p.project_id) AS project_count " +
                "FROM clients c " +
                "LEFT JOIN projects p ON p.client_id = c.client_id " +
                "WHERE c.client_id = ? " +
                "GROUP BY c.client_id, c.client_name, c.email, c.phone, c.address, c.created_at";

        String projectsSql =
                "SELECT project_id, project_name, start_date, expected_end_date, budget, status " +
                "FROM projects WHERE client_id = ? ORDER BY project_id DESC";

        try (Connection con = DBConnection.getConnection()) {
            Map<String, Object> client = null;

            try (PreparedStatement ps = con.prepareStatement(clientSql)) {
                ps.setInt(1, clientId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        client = mapClientRow(rs);
                    }
                }
            }

            if (client == null) {
                sendJsonMessage(response, 404, false, "Client not found.");
                return;
            }

            List<Map<String, Object>> linkedProjects = new ArrayList<>();
            try (PreparedStatement ps = con.prepareStatement(projectsSql)) {
                ps.setInt(1, clientId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> project = new HashMap<>();
                        project.put("projectId", rs.getInt("project_id"));
                        project.put("projectName", rs.getString("project_name"));
                        Date startDate = rs.getDate("start_date");
                        project.put("startDate", startDate == null ? "" : startDate.toString());
                        Date endDate = rs.getDate("expected_end_date");
                        project.put("expectedEndDate", endDate == null ? "" : endDate.toString());
                        project.put("budget", rs.getBigDecimal("budget"));
                        project.put("status", rs.getString("status"));
                        linkedProjects.add(project);
                    }
                }
            }

            client.put("projects", linkedProjects);
            response.getWriter().write(gson.toJson(client));

        } catch (SQLException e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not retrieve client details.");
        }
    }

    private Map<String, Object> mapClientRow(ResultSet rs) throws SQLException {
        Map<String, Object> client = new HashMap<>();
        client.put("clientId", rs.getInt("client_id"));
        client.put("clientName", rs.getString("client_name"));
        client.put("email", rs.getString("email") == null ? "" : rs.getString("email"));
        client.put("phone", rs.getString("phone") == null ? "" : rs.getString("phone"));
        client.put("address", rs.getString("address") == null ? "" : rs.getString("address"));
        Timestamp createdAt = rs.getTimestamp("created_at");
        client.put("createdAt", createdAt == null ? "" : createdAt.toString());
        client.put("projectCount", rs.getInt("project_count"));
        return client;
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

            String name = getString(data, "clientName");
            String email = getString(data, "email");
            String phone = getString(data, "phone");
            String address = getString(data, "address");

            String validationError = validateClientFields(name, email, phone);
            if (validationError != null) {
                sendJsonMessage(response, 400, false, validationError);
                return;
            }

            String sql =
                    "INSERT INTO clients (client_name, email, phone, address) " +
                    "VALUES (?, ?, ?, ?)";

            try (Connection con = DBConnection.getConnection();
                 PreparedStatement ps = con.prepareStatement(
                         sql, PreparedStatement.RETURN_GENERATED_KEYS)) {

                ps.setString(1, name);
                ps.setString(2, email.isBlank() ? null : email);
                ps.setString(3, phone.isBlank() ? null : phone);
                ps.setString(4, address.isBlank() ? null : address);

                ps.executeUpdate();

                try (ResultSet rs = ps.getGeneratedKeys()) {
                    int clientId = rs.next() ? rs.getInt(1) : 0;

                    Map<String, Object> result = new HashMap<>();
                    result.put("success", true);
                    result.put("clientId", clientId);
                    result.put("clientName", name);
                    result.put("message", "Client saved successfully.");

                    response.setStatus(201);
                    response.getWriter().write(gson.toJson(result));
                }
            }

        } catch (JsonParseException | IllegalStateException e) {
            sendJsonMessage(response, 400, false, "Invalid JSON request payload.");
        } catch (SQLException e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not save client.");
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

        try {
            JsonObject data = readJsonBody(request);
            if (data == null) {
                sendJsonMessage(response, 400, false, "Invalid request data.");
                return;
            }

            int clientId = getPositiveInt(data, "clientId", request.getParameter("id"));
            if (clientId <= 0) {
                sendJsonMessage(response, 400, false, "Valid client ID is required.");
                return;
            }

            String name = getString(data, "clientName");
            String email = getString(data, "email");
            String phone = getString(data, "phone");
            String address = getString(data, "address");

            String validationError = validateClientFields(name, email, phone);
            if (validationError != null) {
                sendJsonMessage(response, 400, false, validationError);
                return;
            }

            String sql =
                    "UPDATE clients SET client_name = ?, email = ?, phone = ?, address = ? " +
                    "WHERE client_id = ?";

            try (Connection con = DBConnection.getConnection();
                 PreparedStatement ps = con.prepareStatement(sql)) {

                ps.setString(1, name);
                ps.setString(2, email.isBlank() ? null : email);
                ps.setString(3, phone.isBlank() ? null : phone);
                ps.setString(4, address.isBlank() ? null : address);
                ps.setInt(5, clientId);

                int updated = ps.executeUpdate();
                if (updated == 0) {
                    sendJsonMessage(response, 404, false, "Client not found.");
                    return;
                }
            }

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("clientId", clientId);
            result.put("clientName", name);
            result.put("message", "Client updated successfully.");

            response.setStatus(200);
            response.getWriter().write(gson.toJson(result));

        } catch (JsonParseException | IllegalStateException e) {
            sendJsonMessage(response, 400, false, "Invalid JSON request payload.");
        } catch (SQLException e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not update client.");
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

        int clientId = getPositiveInt(null, "clientId", request.getParameter("id"));
        if (clientId <= 0) {
            sendJsonMessage(response, 400, false, "Valid client ID is required.");
            return;
        }

        try (Connection con = DBConnection.getConnection()) {
            try (PreparedStatement existsPs = con.prepareStatement(
                    "SELECT 1 FROM clients WHERE client_id = ?")) {
                existsPs.setInt(1, clientId);
                try (ResultSet rs = existsPs.executeQuery()) {
                    if (!rs.next()) {
                        sendJsonMessage(response, 404, false, "Client not found.");
                        return;
                    }
                }
            }

            try (PreparedStatement checkPs = con.prepareStatement(
                    "SELECT COUNT(*) FROM projects WHERE client_id = ?")) {
                checkPs.setInt(1, clientId);
                try (ResultSet rs = checkPs.executeQuery()) {
                    int projectCount = rs.next() ? rs.getInt(1) : 0;
                    if (projectCount > 0) {
                        sendJsonMessage(
                                response,
                                409,
                                false,
                                "Cannot delete this client because it is associated with "
                                        + projectCount
                                        + (projectCount == 1 ? " project" : " projects")
                                        + ". Reassign or remove those projects first."
                        );
                        return;
                    }
                }
            }

            try (PreparedStatement deletePs = con.prepareStatement(
                    "DELETE FROM clients WHERE client_id = ?")) {
                deletePs.setInt(1, clientId);
                int deleted = deletePs.executeUpdate();
                if (deleted == 0) {
                    sendJsonMessage(response, 404, false, "Client not found.");
                    return;
                }
            }

            sendJsonMessage(response, 200, true, "Client deleted successfully.");

        } catch (SQLIntegrityConstraintViolationException e) {
            sendJsonMessage(
                    response,
                    409,
                    false,
                    "Cannot delete this client because it is linked to existing projects."
            );
        } catch (SQLException e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not delete client.");
        }
    }
}
