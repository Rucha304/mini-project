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
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@WebServlet(urlPatterns = {"/projects-data", "/project-managers"})
public class ProjectServlet extends HttpServlet {

    private static final Set<String> ALLOWED_STATUSES = Set.of(
            "Created", "Planning", "In Progress",
            "On Hold", "Completed", "Cancelled"
    );

    private static final String BASE_PROJECT_SELECT =
            "SELECT p.project_id, p.project_name, p.description, p.client_id, p.manager_id, " +
            "p.start_date, p.expected_end_date, p.actual_end_date, p.budget, p.status, p.created_at, " +
            "c.client_name, c.email AS client_email, c.phone AS client_phone, " +
            "u.full_name AS manager_name, " +
            "(SELECT COUNT(*) FROM estimates e WHERE e.project_id = p.project_id) AS estimate_count, " +
            "(SELECT COUNT(*) FROM invoices i WHERE i.project_id = p.project_id) AS invoice_count, " +
            "(SELECT COUNT(*) FROM designs d WHERE d.project_id = p.project_id) AS design_count " +
            "FROM projects p " +
            "INNER JOIN clients c ON p.client_id = c.client_id " +
            "LEFT JOIN users u ON p.manager_id = u.user_id ";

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
        StringBuilder json = new StringBuilder();
        try (BufferedReader reader = request.getReader()) {
            String line;
            while ((line = reader.readLine()) != null) {
                json.append(line);
            }
        }
        String raw = json.toString().trim();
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

    private Integer parseOptionalPositiveInt(JsonObject data, String key) {
        String text = getString(data, key);
        if (text.isBlank()) {
            return null;
        }
        int parsed = Integer.parseInt(text);
        if (parsed <= 0) {
            throw new IllegalArgumentException("Invalid " + key + ".");
        }
        return parsed;
    }

    private LocalDate parseOptionalDate(String text, String fieldLabel) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Invalid " + fieldLabel + ".");
        }
    }

    private void setDate(PreparedStatement ps, int index, LocalDate date) throws SQLException {
        if (date == null) {
            ps.setNull(index, Types.DATE);
        } else {
            ps.setDate(index, Date.valueOf(date));
        }
    }

    private void setNullableInt(PreparedStatement ps, int index, Integer value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setInt(index, value);
        }
    }

    private boolean recordExists(Connection con, String sql, int id) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private Map<String, Object> mapProjectRow(ResultSet rs) throws SQLException {
        Map<String, Object> project = new HashMap<>();
        project.put("projectId", rs.getInt("project_id"));
        project.put("projectName", rs.getString("project_name"));
        project.put("description", rs.getString("description") == null ? "" : rs.getString("description"));
        project.put("clientId", rs.getInt("client_id"));
        project.put("clientName", rs.getString("client_name"));
        project.put("clientEmail", rs.getString("client_email") == null ? "" : rs.getString("client_email"));
        project.put("clientPhone", rs.getString("client_phone") == null ? "" : rs.getString("client_phone"));

        int managerId = rs.getInt("manager_id");
        if (rs.wasNull()) {
            project.put("managerId", null);
            project.put("managerName", "");
        } else {
            project.put("managerId", managerId);
            project.put("managerName", rs.getString("manager_name") == null ? "" : rs.getString("manager_name"));
        }

        Date startDate = rs.getDate("start_date");
        project.put("startDate", startDate == null ? "" : startDate.toString());

        Date expectedEndDate = rs.getDate("expected_end_date");
        project.put("expectedEndDate", expectedEndDate == null ? "" : expectedEndDate.toString());

        Date actualEndDate = rs.getDate("actual_end_date");
        project.put("actualEndDate", actualEndDate == null ? "" : actualEndDate.toString());

        project.put("budget", rs.getBigDecimal("budget"));
        project.put("status", rs.getString("status"));

        Timestamp createdAt = rs.getTimestamp("created_at");
        project.put("createdAt", createdAt == null ? "" : createdAt.toString());

        project.put("estimateCount", rs.getInt("estimate_count"));
        project.put("invoiceCount", rs.getInt("invoice_count"));
        project.put("designCount", rs.getInt("design_count"));
        return project;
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

        if ("/project-managers".equals(request.getServletPath())) {
            getManagers(response);
            return;
        }

        String idParam = request.getParameter("id");
        if (idParam != null && !idParam.trim().isEmpty()) {
            int projectId;
            try {
                projectId = Integer.parseInt(idParam.trim());
            } catch (NumberFormatException e) {
                sendJsonMessage(response, 400, false, "Invalid project ID.");
                return;
            }
            if (projectId <= 0) {
                sendJsonMessage(response, 400, false, "Invalid project ID.");
                return;
            }
            getProjectById(projectId, response);
            return;
        }

        getProjects(response);
    }

    private void getManagers(HttpServletResponse response) throws IOException {
        String sql =
                "SELECT user_id, full_name, role " +
                "FROM users WHERE status = 'Active' " +
                "ORDER BY full_name ASC";

        List<Map<String, Object>> managers = new ArrayList<>();

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                Map<String, Object> manager = new HashMap<>();
                manager.put("userId", rs.getInt("user_id"));
                manager.put("fullName", rs.getString("full_name"));
                manager.put("role", rs.getString("role"));
                managers.add(manager);
            }

            response.getWriter().write(gson.toJson(managers));

        } catch (SQLException e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not retrieve project managers.");
        }
    }

    private void getProjects(HttpServletResponse response) throws IOException {
        String sql = BASE_PROJECT_SELECT + "ORDER BY p.project_id DESC";
        List<Map<String, Object>> projects = new ArrayList<>();

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                projects.add(mapProjectRow(rs));
            }

            response.getWriter().write(gson.toJson(projects));

        } catch (SQLException e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not retrieve projects.");
        }
    }

    private void getProjectById(int projectId, HttpServletResponse response) throws IOException {
        String sql = BASE_PROJECT_SELECT + "WHERE p.project_id = ?";

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setInt(1, projectId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    sendJsonMessage(response, 404, false, "Project not found.");
                    return;
                }
                response.getWriter().write(gson.toJson(mapProjectRow(rs)));
            }

        } catch (SQLException e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not retrieve project details.");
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

        if ("/project-managers".equals(request.getServletPath())) {
            sendJsonMessage(response, 405, false, "Method not allowed.");
            return;
        }

        try {
            JsonObject data = readJsonBody(request);
            if (data == null) {
                sendJsonMessage(response, 400, false, "Invalid request data.");
                return;
            }
            saveProject(data, response);

        } catch (JsonParseException | IllegalStateException e) {
            sendJsonMessage(response, 400, false, "Invalid JSON request payload.");
        } catch (NumberFormatException e) {
            sendJsonMessage(response, 400, false, "Invalid number format.");
        } catch (IllegalArgumentException e) {
            sendJsonMessage(response, 400, false, e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not save project.");
        }
    }

    private void saveProject(JsonObject data, HttpServletResponse response) throws Exception {
        String projectName = getString(data, "projectName");
        String clientIdText = getString(data, "clientId");
        String startDateText = getString(data, "startDate");
        String expectedEndDateText = getString(data, "expectedEndDate");
        String actualEndDateText = getString(data, "actualEndDate");
        String budgetText = getString(data, "budget");
        String description = getString(data, "description");
        String status = getString(data, "status");

        if (projectName.isBlank() || clientIdText.isBlank()) {
            sendJsonMessage(response, 400, false, "Project name and client are required.");
            return;
        }
        if (projectName.length() > 150) {
            sendJsonMessage(response, 400, false, "Project name must not exceed 150 characters.");
            return;
        }

        int clientId = Integer.parseInt(clientIdText);
        if (clientId <= 0) {
            sendJsonMessage(response, 400, false, "Valid client is required.");
            return;
        }

        Integer managerId = parseOptionalPositiveInt(data, "managerId");
        BigDecimal budget = new BigDecimal(budgetText.isBlank() ? "0" : budgetText);
        if (budget.signum() < 0) {
            sendJsonMessage(response, 400, false, "Budget cannot be negative.");
            return;
        }

        if (status.isBlank()) {
            status = "Planning";
        }
        if (!ALLOWED_STATUSES.contains(status)) {
            sendJsonMessage(response, 400, false, "Invalid project status.");
            return;
        }

        LocalDate startDate = parseOptionalDate(startDateText, "start date");
        LocalDate expectedEndDate = parseOptionalDate(expectedEndDateText, "expected end date");
        LocalDate actualEndDate = parseOptionalDate(actualEndDateText, "actual end date");

        if (startDate != null && expectedEndDate != null && expectedEndDate.isBefore(startDate)) {
            sendJsonMessage(response, 400, false, "Expected end date cannot be earlier than start date.");
            return;
        }
        if (startDate != null && actualEndDate != null && actualEndDate.isBefore(startDate)) {
            sendJsonMessage(response, 400, false, "Actual end date cannot be earlier than start date.");
            return;
        }

        String sql =
                "INSERT INTO projects " +
                "(project_name, description, client_id, manager_id, start_date, " +
                "expected_end_date, actual_end_date, budget, status) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";

        int projectId = 0;

        try (Connection con = DBConnection.getConnection()) {
            if (!recordExists(con, "SELECT 1 FROM clients WHERE client_id = ?", clientId)) {
                sendJsonMessage(response, 400, false, "Selected client not found.");
                return;
            }
            if (managerId != null
                    && !recordExists(con, "SELECT 1 FROM users WHERE user_id = ? AND status = 'Active'", managerId)) {
                sendJsonMessage(response, 400, false, "Selected project manager not found.");
                return;
            }

            try (PreparedStatement ps = con.prepareStatement(
                    sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, projectName);
                ps.setString(2, description);
                ps.setInt(3, clientId);
                setNullableInt(ps, 4, managerId);
                setDate(ps, 5, startDate);
                setDate(ps, 6, expectedEndDate);
                setDate(ps, 7, actualEndDate);
                ps.setBigDecimal(8, budget);
                ps.setString(9, status);
                ps.executeUpdate();

                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        projectId = keys.getInt(1);
                    }
                }
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("projectId", projectId);
        result.put("message", "Project saved successfully.");

        response.setStatus(201);
        response.getWriter().write(gson.toJson(result));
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

        if ("/project-managers".equals(request.getServletPath())) {
            sendJsonMessage(response, 405, false, "Method not allowed.");
            return;
        }

        try {
            JsonObject data = readJsonBody(request);
            if (data == null) {
                sendJsonMessage(response, 400, false, "Invalid request data.");
                return;
            }

            int projectId = getPositiveInt(data, "projectId", request.getParameter("id"));
            if (projectId <= 0) {
                sendJsonMessage(response, 400, false, "Valid project ID is required.");
                return;
            }

            boolean isStatusOnly = !data.has("projectName") && !data.has("clientId") && data.has("status");
            if (isStatusOnly) {
                updateProjectStatusOnly(projectId, getString(data, "status"), response);
                return;
            }

            updateProjectFull(projectId, data, response);

        } catch (JsonParseException | IllegalStateException e) {
            sendJsonMessage(response, 400, false, "Invalid JSON request payload.");
        } catch (NumberFormatException e) {
            sendJsonMessage(response, 400, false, "Invalid number format.");
        } catch (IllegalArgumentException e) {
            sendJsonMessage(response, 400, false, e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not update project.");
        }
    }

    private void updateProjectStatusOnly(int projectId,
                                         String status,
                                         HttpServletResponse response) throws Exception {
        if (status.isBlank() || !ALLOWED_STATUSES.contains(status)) {
            sendJsonMessage(response, 400, false, "Invalid project status.");
            return;
        }

        String sql = "UPDATE projects SET status = ? WHERE project_id = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setInt(2, projectId);
            int updated = ps.executeUpdate();
            if (updated == 0) {
                sendJsonMessage(response, 404, false, "Project not found.");
                return;
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("projectId", projectId);
        result.put("status", status);
        result.put("message", "Project status updated successfully.");

        response.setStatus(200);
        response.getWriter().write(gson.toJson(result));
    }

    private void updateProjectFull(int projectId,
                                   JsonObject data,
                                   HttpServletResponse response) throws Exception {
        String projectName = getString(data, "projectName");
        String clientIdText = getString(data, "clientId");
        String startDateText = getString(data, "startDate");
        String expectedEndDateText = getString(data, "expectedEndDate");
        String actualEndDateText = getString(data, "actualEndDate");
        String budgetText = getString(data, "budget");
        String description = getString(data, "description");
        String status = getString(data, "status");

        if (projectName.isBlank() || clientIdText.isBlank()) {
            sendJsonMessage(response, 400, false, "Project name and client are required.");
            return;
        }
        if (projectName.length() > 150) {
            sendJsonMessage(response, 400, false, "Project name must not exceed 150 characters.");
            return;
        }

        int clientId = Integer.parseInt(clientIdText);
        if (clientId <= 0) {
            sendJsonMessage(response, 400, false, "Valid client is required.");
            return;
        }

        Integer managerId = parseOptionalPositiveInt(data, "managerId");
        BigDecimal budget = new BigDecimal(budgetText.isBlank() ? "0" : budgetText);
        if (budget.signum() < 0) {
            sendJsonMessage(response, 400, false, "Budget cannot be negative.");
            return;
        }

        if (status.isBlank() || !ALLOWED_STATUSES.contains(status)) {
            sendJsonMessage(response, 400, false, "Invalid project status.");
            return;
        }

        LocalDate startDate = parseOptionalDate(startDateText, "start date");
        LocalDate expectedEndDate = parseOptionalDate(expectedEndDateText, "expected end date");
        LocalDate actualEndDate = parseOptionalDate(actualEndDateText, "actual end date");

        if (startDate != null && expectedEndDate != null && expectedEndDate.isBefore(startDate)) {
            sendJsonMessage(response, 400, false, "Expected end date cannot be earlier than start date.");
            return;
        }
        if (startDate != null && actualEndDate != null && actualEndDate.isBefore(startDate)) {
            sendJsonMessage(response, 400, false, "Actual end date cannot be earlier than start date.");
            return;
        }

        String sql =
                "UPDATE projects SET " +
                "project_name = ?, description = ?, client_id = ?, manager_id = ?, " +
                "start_date = ?, expected_end_date = ?, actual_end_date = ?, " +
                "budget = ?, status = ? " +
                "WHERE project_id = ?";

        try (Connection con = DBConnection.getConnection()) {
            if (!recordExists(con, "SELECT 1 FROM projects WHERE project_id = ?", projectId)) {
                sendJsonMessage(response, 404, false, "Project not found.");
                return;
            }
            if (!recordExists(con, "SELECT 1 FROM clients WHERE client_id = ?", clientId)) {
                sendJsonMessage(response, 400, false, "Selected client not found.");
                return;
            }
            if (managerId != null
                    && !recordExists(con, "SELECT 1 FROM users WHERE user_id = ? AND status = 'Active'", managerId)) {
                sendJsonMessage(response, 400, false, "Selected project manager not found.");
                return;
            }

            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setString(1, projectName);
                ps.setString(2, description);
                ps.setInt(3, clientId);
                setNullableInt(ps, 4, managerId);
                setDate(ps, 5, startDate);
                setDate(ps, 6, expectedEndDate);
                setDate(ps, 7, actualEndDate);
                ps.setBigDecimal(8, budget);
                ps.setString(9, status);
                ps.setInt(10, projectId);
                ps.executeUpdate();
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("projectId", projectId);
        result.put("message", "Project updated successfully.");

        response.setStatus(200);
        response.getWriter().write(gson.toJson(result));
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

        if ("/project-managers".equals(request.getServletPath())) {
            sendJsonMessage(response, 405, false, "Method not allowed.");
            return;
        }

        int projectId = getPositiveInt(null, "projectId", request.getParameter("id"));
        if (projectId <= 0) {
            sendJsonMessage(response, 400, false, "Valid project ID is required.");
            return;
        }

        try (Connection con = DBConnection.getConnection()) {
            if (!recordExists(con, "SELECT 1 FROM projects WHERE project_id = ?", projectId)) {
                sendJsonMessage(response, 404, false, "Project not found.");
                return;
            }

            int estimateCount = countReferences(con, "SELECT COUNT(*) FROM estimates WHERE project_id = ?", projectId);
            int invoiceCount = countReferences(con, "SELECT COUNT(*) FROM invoices WHERE project_id = ?", projectId);
            int designCount = countReferences(con, "SELECT COUNT(*) FROM designs WHERE project_id = ?", projectId);

            if (estimateCount > 0 || invoiceCount > 0 || designCount > 0) {
                List<String> linked = new ArrayList<>();
                if (estimateCount > 0) {
                    linked.add(estimateCount + (estimateCount == 1 ? " estimate" : " estimates"));
                }
                if (invoiceCount > 0) {
                    linked.add(invoiceCount + (invoiceCount == 1 ? " invoice" : " invoices"));
                }
                if (designCount > 0) {
                    linked.add(designCount + (designCount == 1 ? " design" : " designs"));
                }
                sendJsonMessage(
                        response,
                        409,
                        false,
                        "Cannot delete this project because it has linked records: "
                                + String.join(", ", linked)
                                + ". Remove those records first to preserve project and financial integrity."
                );
                return;
            }

            try (PreparedStatement ps = con.prepareStatement(
                    "DELETE FROM projects WHERE project_id = ?")) {
                ps.setInt(1, projectId);
                int deleted = ps.executeUpdate();
                if (deleted == 0) {
                    sendJsonMessage(response, 404, false, "Project not found.");
                    return;
                }
            }

            sendJsonMessage(response, 200, true, "Project deleted successfully.");

        } catch (SQLIntegrityConstraintViolationException e) {
            sendJsonMessage(
                    response,
                    409,
                    false,
                    "Cannot delete this project because it is referenced by related records."
            );
        } catch (SQLException e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not delete project.");
        }
    }

    private int countReferences(Connection con, String sql, int projectId) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, projectId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }
}
