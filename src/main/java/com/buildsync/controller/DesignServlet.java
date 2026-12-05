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
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@WebServlet("/designs-data")
public class DesignServlet extends HttpServlet {

    private static final Set<String> ALLOWED_STATUSES = Set.of(
            "Draft",
            "Submitted",
            "Under Review",
            "Revision Required",
            "Approved",
            "Rejected"
    );

    private static final String BASE_DESIGN_SELECT =
            "SELECT d.design_id, d.project_id, d.design_name, d.description, d.file_path, " +
            "d.version, d.status, d.submitted_by, d.reviewed_by, d.created_at, " +
            "p.project_name, p.status AS project_status, c.client_name, " +
            "su.full_name AS submitted_by_name, ru.full_name AS reviewed_by_name " +
            "FROM designs d " +
            "INNER JOIN projects p ON d.project_id = p.project_id " +
            "INNER JOIN clients c ON p.client_id = c.client_id " +
            "LEFT JOIN users su ON d.submitted_by = su.user_id " +
            "LEFT JOIN users ru ON d.reviewed_by = ru.user_id ";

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

    private Integer parseOptionalPositiveInt(JsonObject data, String key) {
        String raw = getString(data, key);
        if (raw.isBlank()) {
            return null;
        }
        int val = parsePositiveInt(raw);
        if (val <= 0) {
            throw new IllegalArgumentException("Invalid " + key + ".");
        }
        return val;
    }

    private boolean recordExists(Connection con, String sql, int id) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private void setNullableInt(PreparedStatement ps, int index, Integer value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setInt(index, value);
        }
    }

    private Map<String, Object> mapDesignRow(ResultSet rs) throws SQLException {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("designId", rs.getInt("design_id"));
        d.put("projectId", rs.getInt("project_id"));
        d.put("projectName", rs.getString("project_name"));
        d.put("projectStatus", rs.getString("project_status"));
        d.put("clientName", rs.getString("client_name"));
        d.put("designName", rs.getString("design_name"));
        d.put("description", rs.getString("description") == null ? "" : rs.getString("description"));
        d.put("filePath", rs.getString("file_path") == null ? "" : rs.getString("file_path"));
        d.put("version", rs.getString("version") == null ? "" : rs.getString("version"));
        d.put("status", rs.getString("status"));

        int subBy = rs.getInt("submitted_by");
        d.put("submittedBy", rs.wasNull() ? null : subBy);
        d.put("submittedByName", rs.getString("submitted_by_name") == null ? "" : rs.getString("submitted_by_name"));

        int revBy = rs.getInt("reviewed_by");
        d.put("reviewedBy", rs.wasNull() ? null : revBy);
        d.put("reviewedByName", rs.getString("reviewed_by_name") == null ? "" : rs.getString("reviewed_by_name"));

        Timestamp createdAt = rs.getTimestamp("created_at");
        d.put("createdAt", createdAt == null ? "" : createdAt.toString());
        return d;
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
            int designId = parsePositiveInt(idParam);
            if (designId <= 0) {
                sendJsonMessage(response, 400, false, "Invalid design ID.");
                return;
            }
            getDesignById(designId, response);
            return;
        }

        getAllDesigns(response);
    }

    private void getAllDesigns(HttpServletResponse response) throws IOException {
        String sql = BASE_DESIGN_SELECT + "ORDER BY d.design_id DESC";
        List<Map<String, Object>> designs = new ArrayList<>();

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                designs.add(mapDesignRow(rs));
            }
            response.getWriter().write(gson.toJson(designs));
        } catch (SQLException e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not retrieve designs.");
        }
    }

    private void getDesignById(int designId, HttpServletResponse response) throws IOException {
        String sql = BASE_DESIGN_SELECT + "WHERE d.design_id = ?";

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, designId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    sendJsonMessage(response, 404, false, "Design not found.");
                    return;
                }
                response.getWriter().write(gson.toJson(mapDesignRow(rs)));
            }
        } catch (SQLException e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not retrieve design details.");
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

        int currentUserId = ((Number) request.getSession(false).getAttribute("userId")).intValue();

        try {
            JsonObject data = readJsonBody(request);
            if (data == null) {
                sendJsonMessage(response, 400, false, "Invalid request data.");
                return;
            }

            int projectId = parsePositiveInt(getString(data, "projectId"));
            String designName = getString(data, "designName");
            String description = getString(data, "description");
            String filePath = getString(data, "filePath");
            String version = getString(data, "version");
            String status = getString(data, "status");

            if (projectId <= 0 || designName.isBlank()) {
                sendJsonMessage(response, 400, false, "Project and design name are required.");
                return;
            }
            if (designName.length() > 150) {
                sendJsonMessage(response, 400, false, "Design name must not exceed 150 characters.");
                return;
            }
            if (filePath.length() > 255) {
                sendJsonMessage(response, 400, false, "File path / reference must not exceed 255 characters.");
                return;
            }
            if (version.isBlank()) {
                version = "v1.0";
            }
            if (version.length() > 30) {
                sendJsonMessage(response, 400, false, "Version must not exceed 30 characters.");
                return;
            }
            if (status.isBlank()) {
                status = "Draft";
            }
            if (!ALLOWED_STATUSES.contains(status)) {
                sendJsonMessage(response, 400, false, "Invalid design status.");
                return;
            }

            Integer submittedBy = parseOptionalPositiveInt(data, "submittedBy");
            if (submittedBy == null) {
                submittedBy = currentUserId;
            }
            Integer reviewedBy = parseOptionalPositiveInt(data, "reviewedBy");

            int designId = 0;
            try (Connection con = DBConnection.getConnection()) {
                if (!recordExists(con, "SELECT 1 FROM projects WHERE project_id = ?", projectId)) {
                    sendJsonMessage(response, 400, false, "Selected project not found.");
                    return;
                }
                if (!recordExists(con, "SELECT 1 FROM users WHERE user_id = ?", submittedBy)) {
                    sendJsonMessage(response, 400, false, "Selected submitter user not found.");
                    return;
                }
                if (reviewedBy != null && !recordExists(con, "SELECT 1 FROM users WHERE user_id = ?", reviewedBy)) {
                    sendJsonMessage(response, 400, false, "Selected reviewer user not found.");
                    return;
                }

                String sql =
                        "INSERT INTO designs " +
                        "(project_id, design_name, description, file_path, version, status, submitted_by, reviewed_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

                try (PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, projectId);
                    ps.setString(2, designName);
                    ps.setString(3, description.isBlank() ? null : description);
                    ps.setString(4, filePath.isBlank() ? null : filePath);
                    ps.setString(5, version);
                    ps.setString(6, status);
                    setNullableInt(ps, 7, submittedBy);
                    setNullableInt(ps, 8, reviewedBy);
                    ps.executeUpdate();

                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (keys.next()) {
                            designId = keys.getInt(1);
                        }
                    }
                }
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("success", true);
            result.put("designId", designId);
            result.put("message", "Design saved successfully.");

            response.setStatus(201);
            response.getWriter().write(gson.toJson(result));

        } catch (JsonParseException | IllegalStateException e) {
            sendJsonMessage(response, 400, false, "Invalid JSON request payload.");
        } catch (IllegalArgumentException e) {
            sendJsonMessage(response, 400, false, e.getMessage());
        } catch (SQLException e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not save design.");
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

            int designId = parsePositiveInt(getString(data, "designId"));
            if (designId <= 0) {
                designId = parsePositiveInt(request.getParameter("id"));
            }
            if (designId <= 0) {
                sendJsonMessage(response, 400, false, "Valid design ID is required.");
                return;
            }

            int projectId = parsePositiveInt(getString(data, "projectId"));
            String designName = getString(data, "designName");
            String description = getString(data, "description");
            String filePath = getString(data, "filePath");
            String version = getString(data, "version");
            String status = getString(data, "status");

            if (projectId <= 0 || designName.isBlank()) {
                sendJsonMessage(response, 400, false, "Project and design name are required.");
                return;
            }
            if (designName.length() > 150) {
                sendJsonMessage(response, 400, false, "Design name must not exceed 150 characters.");
                return;
            }
            if (filePath.length() > 255) {
                sendJsonMessage(response, 400, false, "File path / reference must not exceed 255 characters.");
                return;
            }
            if (version.length() > 30) {
                sendJsonMessage(response, 400, false, "Version must not exceed 30 characters.");
                return;
            }
            if (!ALLOWED_STATUSES.contains(status)) {
                sendJsonMessage(response, 400, false, "Invalid design status.");
                return;
            }

            Integer submittedBy = parseOptionalPositiveInt(data, "submittedBy");
            Integer reviewedBy = parseOptionalPositiveInt(data, "reviewedBy");

            try (Connection con = DBConnection.getConnection()) {
                if (!recordExists(con, "SELECT 1 FROM designs WHERE design_id = ?", designId)) {
                    sendJsonMessage(response, 404, false, "Design not found.");
                    return;
                }
                if (!recordExists(con, "SELECT 1 FROM projects WHERE project_id = ?", projectId)) {
                    sendJsonMessage(response, 400, false, "Selected project not found.");
                    return;
                }
                if (submittedBy != null && !recordExists(con, "SELECT 1 FROM users WHERE user_id = ?", submittedBy)) {
                    sendJsonMessage(response, 400, false, "Selected submitter user not found.");
                    return;
                }
                if (reviewedBy != null && !recordExists(con, "SELECT 1 FROM users WHERE user_id = ?", reviewedBy)) {
                    sendJsonMessage(response, 400, false, "Selected reviewer user not found.");
                    return;
                }

                String sql =
                        "UPDATE designs SET project_id = ?, design_name = ?, description = ?, " +
                        "file_path = ?, version = ?, status = ?, submitted_by = ?, reviewed_by = ? " +
                        "WHERE design_id = ?";

                try (PreparedStatement ps = con.prepareStatement(sql)) {
                    ps.setInt(1, projectId);
                    ps.setString(2, designName);
                    ps.setString(3, description.isBlank() ? null : description);
                    ps.setString(4, filePath.isBlank() ? null : filePath);
                    ps.setString(5, version.isBlank() ? "v1.0" : version);
                    ps.setString(6, status);
                    setNullableInt(ps, 7, submittedBy);
                    setNullableInt(ps, 8, reviewedBy);
                    ps.setInt(9, designId);
                    ps.executeUpdate();
                }
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("success", true);
            result.put("designId", designId);
            result.put("message", "Design updated successfully.");
            response.setStatus(200);
            response.getWriter().write(gson.toJson(result));

        } catch (JsonParseException | IllegalStateException e) {
            sendJsonMessage(response, 400, false, "Invalid JSON request payload.");
        } catch (IllegalArgumentException e) {
            sendJsonMessage(response, 400, false, e.getMessage());
        } catch (SQLException e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not update design.");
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

        int designId = parsePositiveInt(request.getParameter("id"));
        if (designId <= 0) {
            sendJsonMessage(response, 400, false, "Valid design ID is required.");
            return;
        }

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("DELETE FROM designs WHERE design_id = ?")) {
            ps.setInt(1, designId);
            int deleted = ps.executeUpdate();
            if (deleted == 0) {
                sendJsonMessage(response, 404, false, "Design not found.");
                return;
            }
            sendJsonMessage(response, 200, true, "Design deleted successfully.");
        } catch (SQLException e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not delete design.");
        }
    }
}
