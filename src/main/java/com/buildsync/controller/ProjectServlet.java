
package com.buildsync.controller;

import com.buildsync.database.DBConnection;
import com.google.gson.Gson;
import com.google.gson.JsonObject;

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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@WebServlet(urlPatterns = {"/projects-data", "/clients-data"})
public class ProjectServlet extends HttpServlet {

    private final Gson gson = new Gson();
    private boolean isLoggedIn(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
    
        System.out.println("PROJECT REQUEST SESSION: " +
                (session == null ? "NULL" : session.getId()));
    
        System.out.println("PROJECT REQUEST USER: " +
                (session == null ? "NULL" : session.getAttribute("userId")));
    
        return session != null && session.getAttribute("userId") != null;
    }
    @Override
    protected void doGet(HttpServletRequest request,
                         HttpServletResponse response)
            throws ServletException, IOException {

        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        if (!isLoggedIn(request)) {
            response.sendError(401, "Please log in first.");
            return;
        }

        if ("/clients-data".equals(request.getServletPath())) {
            getClients(response);
        } else {
            getProjects(response);
        }
    }

    private void getProjects(HttpServletResponse response)
            throws IOException {

        String sql = """
            SELECT p.project_id, p.project_name, p.start_date,
                   p.budget, p.status, c.client_name
            FROM projects p
            INNER JOIN clients c ON p.client_id = c.client_id
            ORDER BY p.project_id DESC
            """;

        List<Map<String, Object>> projects = new ArrayList<>();

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                Map<String, Object> project = new HashMap<>();
                project.put("projectId", rs.getInt("project_id"));
                project.put("projectName", rs.getString("project_name"));
                project.put("clientName", rs.getString("client_name"));

                Date date = rs.getDate("start_date");
                project.put("startDate", date == null ? "" : date.toString());

                project.put("budget", rs.getBigDecimal("budget"));
                project.put("status", rs.getString("status"));
                projects.add(project);
            }

            response.getWriter().write(gson.toJson(projects));

        } catch (SQLException e) {
            e.printStackTrace();
            response.sendError(500, "Could not retrieve projects.");
        }
    }

    private void getClients(HttpServletResponse response)
            throws IOException {

        String sql = """
            SELECT client_id, client_name
            FROM clients ORDER BY client_name
            """;

        List<Map<String, Object>> clients = new ArrayList<>();

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                Map<String, Object> client = new HashMap<>();
                client.put("clientId", rs.getInt("client_id"));
                client.put("clientName", rs.getString("client_name"));
                clients.add(client);
            }

            response.getWriter().write(gson.toJson(clients));

        } catch (SQLException e) {
            e.printStackTrace();
            response.sendError(500, "Could not retrieve clients.");
        }
    }

    @Override
    protected void doPost(HttpServletRequest request,
                          HttpServletResponse response)
            throws ServletException, IOException {

        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        if (!isLoggedIn(request)) {
            response.sendError(401, "Please log in first.");
            return;
        }

        try {
            StringBuilder json = new StringBuilder();

            try (BufferedReader reader = request.getReader()) {
                String line;
                while ((line = reader.readLine()) != null) {
                    json.append(line);
                }
            }

            JsonObject data = gson.fromJson(json.toString(), JsonObject.class);

            if (data == null) {
                response.sendError(400, "Invalid request data.");
                return;
            }

            if ("/clients-data".equals(request.getServletPath())) {
                saveClient(data, response);
            } else {
                saveProject(data, response);
            }

        } catch (NumberFormatException e) {
            response.sendError(400, "Invalid number.");
        } catch (IllegalArgumentException e) {
            response.sendError(400, "Invalid date or input.");
        } catch (Exception e) {
            e.printStackTrace();
            response.sendError(500, "Could not save record.");
        }
    }

    private void saveClient(JsonObject data,
                            HttpServletResponse response)
            throws Exception {

        String name = getString(data, "clientName");
        String email = getString(data, "email");
        String phone = getString(data, "phone");
        String address = getString(data, "address");

        if (name.isBlank()) {
            response.sendError(400, "Client name is required.");
            return;
        }

        String sql = """
            INSERT INTO clients (client_name, email, phone, address)
            VALUES (?, ?, ?, ?)
            """;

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
    }

    private void saveProject(JsonObject data,
                             HttpServletResponse response)
            throws Exception {

        String projectName = getString(data, "projectName");
        String clientIdText = getString(data, "clientId");
        String startDateText = getString(data, "startDate");
        String endDateText = getString(data, "expectedEndDate");
        String budgetText = getString(data, "budget");
        String description = getString(data, "description");
        String status = getString(data, "status");

        if (projectName.isBlank() || clientIdText.isBlank()) {
            response.sendError(400, "Project name and client are required.");
            return;
        }

        int clientId = Integer.parseInt(clientIdText);
        BigDecimal budget = new BigDecimal(
                budgetText.isBlank() ? "0" : budgetText);

        if (budget.signum() < 0) {
            response.sendError(400, "Budget cannot be negative.");
            return;
        }

        if (status.isBlank()) status = "Planning";

        if (!List.of("Created", "Planning", "In Progress",
                "On Hold", "Completed").contains(status)) {
            response.sendError(400, "Invalid project status.");
            return;
        }

        String sql = """
            INSERT INTO projects
            (project_name, description, client_id, start_date,
             expected_end_date, budget, status)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """;

        try (Connection con = DBConnection.getConnection()) {

            try (PreparedStatement check = con.prepareStatement(
                    "SELECT client_id FROM clients WHERE client_id = ?")) {

                check.setInt(1, clientId);

                try (ResultSet rs = check.executeQuery()) {
                    if (!rs.next()) {
                        response.sendError(400, "Client not found.");
                        return;
                    }
                }
            }

            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setString(1, projectName.trim());
                ps.setString(2, description);
                ps.setInt(3, clientId);
                setDate(ps, 4, startDateText);
                setDate(ps, 5, endDateText);
                ps.setBigDecimal(6, budget);
                ps.setString(7, status);
                ps.executeUpdate();
            }
        }

        response.setStatus(201);
        response.getWriter().write(
            "{\"success\":true,\"message\":\"Project saved successfully.\"}");
    }

    private String getString(JsonObject data, String key) {
        if (!data.has(key) || data.get(key).isJsonNull()) {
            return "";
        }
        return data.get(key).getAsString().trim();
    }

    private void setDate(PreparedStatement ps, int index, String value)
            throws SQLException {

        if (value == null || value.isBlank()) {
            ps.setNull(index, java.sql.Types.DATE);
        } else {
            ps.setDate(index, Date.valueOf(value));
        }
    }
}
