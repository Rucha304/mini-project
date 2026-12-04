
package com.buildsync.controller;

import com.buildsync.database.DBConnection;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonElement;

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
import java.sql.Statement;

@WebServlet("/boq-data")
public class BOQServlet extends HttpServlet {

    private final Gson gson = new Gson();

    private boolean isLoggedIn(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session != null && session.getAttribute("userId") != null;
    }

    private void sendResponse(
            HttpServletResponse response, int status, String message)
            throws IOException {

        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        JsonObject result = new JsonObject();
        result.addProperty("message", message);

        response.getWriter().write(gson.toJson(result));
    }

    private String getText(JsonObject object, String key) {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            return "";
        }
        return object.get(key).getAsString().trim();
    }

    private BigDecimal getDecimal(JsonObject object, String key) {
        String value = getText(object, key);
        return value.isEmpty() ? BigDecimal.ZERO : new BigDecimal(value);
    }
    
@Override
protected void doGet(
        HttpServletRequest request,
        HttpServletResponse response)
        throws ServletException, IOException {

    response.setContentType("application/json");
    response.setCharacterEncoding("UTF-8");

    if (!isLoggedIn(request)) {
        sendResponse(response, 401, "Please login first.");
        return;
    }

    String estimateIdParam = request.getParameter("estimateId");

    try (Connection conn = DBConnection.getConnection()) {

        if (estimateIdParam == null || estimateIdParam.isEmpty()) {

            JsonArray estimates = new JsonArray();

            String sql =
                "SELECT e.estimate_id, e.project_id, e.estimate_no, " +
                "e.estimate_date, e.valid_until, e.total_cost, " +
                "e.status, p.project_name " +
                "FROM estimates e " +
                "JOIN projects p ON e.project_id = p.project_id " +
                "ORDER BY e.estimate_id DESC";

            try (PreparedStatement ps = conn.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {

                while (rs.next()) {
                    JsonObject obj = new JsonObject();

                    obj.addProperty("estimateId", rs.getInt("estimate_id"));
                    obj.addProperty("projectId", rs.getInt("project_id"));
                    obj.addProperty("estimateNo", rs.getString("estimate_no"));
                    obj.addProperty("projectName", rs.getString("project_name"));
                    obj.addProperty("estimateDate",
                            rs.getString("estimate_date"));
                    obj.addProperty("validUntil",
                            rs.getString("valid_until"));
                    obj.addProperty("totalCost",
                            rs.getBigDecimal("total_cost"));
                    obj.addProperty("status", rs.getString("status"));

                    estimates.add(obj);
                }
            }

            response.getWriter().write(gson.toJson(estimates));
            return;
        }

        int estimateId = Integer.parseInt(estimateIdParam);

        String sql =
            "SELECT e.*, p.project_name " +
            "FROM estimates e " +
            "JOIN projects p ON e.project_id = p.project_id " +
            "WHERE e.estimate_id = ?";

        JsonObject estimate = new JsonObject();

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, estimateId);

            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    sendResponse(response, 404, "Estimate not found.");
                    return;
                }

                estimate.addProperty("estimateId", rs.getInt("estimate_id"));
                estimate.addProperty("projectId", rs.getInt("project_id"));
                estimate.addProperty("projectName", rs.getString("project_name"));
                estimate.addProperty("estimateNo", rs.getString("estimate_no"));
                estimate.addProperty("estimateDate",
                        rs.getString("estimate_date"));
                estimate.addProperty("validUntil",
                        rs.getString("valid_until"));
                estimate.addProperty("description", rs.getString("description"));
                estimate.addProperty("contingency",
                        rs.getBigDecimal("contingency_percent"));
                estimate.addProperty("gst", rs.getBigDecimal("gst_percent"));
                estimate.addProperty("totalCost", rs.getBigDecimal("total_cost"));
            }
        }

        JsonArray items = new JsonArray();

        String itemSQL =
            "SELECT section_name, item_description, specification, " +
            "unit, quantity, rate " +
            "FROM boq_items WHERE estimate_id = ? ORDER BY sort_order, item_id";

        try (PreparedStatement ps = conn.prepareStatement(itemSQL)) {
            ps.setInt(1, estimateId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    JsonObject item = new JsonObject();

                    item.addProperty("section", rs.getString("section_name"));
                    item.addProperty("name", rs.getString("item_description"));
                    item.addProperty("specification",
                            rs.getString("specification"));
                    item.addProperty("unit", rs.getString("unit"));
                    item.addProperty("quantity",
                            rs.getBigDecimal("quantity"));
                    item.addProperty("rate", rs.getBigDecimal("rate"));

                    items.add(item);
                }
            }
        }

        estimate.add("items", items);

        response.getWriter().write(gson.toJson(estimate));

    } catch (Exception e) {
        e.printStackTrace();
        sendResponse(response, 500, "Could not retrieve estimates.");
    }
}

    
    @Override
    protected void doPost(
            HttpServletRequest request,
            HttpServletResponse response)
            throws ServletException, IOException {

        request.setCharacterEncoding("UTF-8");

        if (!isLoggedIn(request)) {
            sendResponse(response, 401, "Please login first.");
            return;
        }

        HttpSession session = request.getSession(false);
        int userId = ((Number) session.getAttribute("userId")).intValue();

        try {
            StringBuilder jsonText = new StringBuilder();
            String line;

            try (BufferedReader reader = request.getReader()) {
                while ((line = reader.readLine()) != null) {
                    jsonText.append(line);
                }
            }

            JsonObject data =
                    JsonParser.parseString(jsonText.toString()).getAsJsonObject();

            int projectId = data.get("projectId").getAsInt();

            String estimateNo = getText(data, "estimateNo");
            String estimateDate = getText(data, "estimateDate");
            String validUntil = getText(data, "validUntil");
            String description = getText(data, "description");

            BigDecimal contingency =
                    getDecimal(data, "contingency");

            BigDecimal gst = getDecimal(data, "gst");

            JsonArray items = data.getAsJsonArray("items");

            if (projectId <= 0 || estimateNo.isEmpty()) {
                sendResponse(response, 400,
                        "Project and estimate number are required.");
                return;
            }

            if (items == null || items.size() == 0) {
                sendResponse(response, 400,
                        "Please add at least one BOQ item.");
                return;
            }

            if (contingency.compareTo(BigDecimal.ZERO) < 0 ||
                    gst.compareTo(BigDecimal.ZERO) < 0) {
                sendResponse(response, 400,
                        "Contingency and GST cannot be negative.");
                return;
            }

            BigDecimal materialCost = BigDecimal.ZERO;

            for (JsonElement element : items) {
                JsonObject item = element.getAsJsonObject();

                String name = getText(item, "name");
                String section = getText(item, "section");
                String unit = getText(item, "unit");

                BigDecimal quantity = getDecimal(item, "quantity");
                BigDecimal rate = getDecimal(item, "rate");

                if (name.isEmpty() || section.isEmpty() ||
                        unit.isEmpty() ||
                        quantity.compareTo(BigDecimal.ZERO) < 0 ||
                        rate.compareTo(BigDecimal.ZERO) < 0) {

                    sendResponse(response, 400,
                            "Please check all BOQ item details.");
                    return;
                }

                materialCost = materialCost.add(
                        quantity.multiply(rate));
            }

            BigDecimal contingencyAmount =
                    materialCost.multiply(contingency)
                            .divide(new BigDecimal("100"));

            BigDecimal subtotal =
                    materialCost.add(contingencyAmount);

            BigDecimal gstAmount =
                    subtotal.multiply(gst)
                            .divide(new BigDecimal("100"));

            BigDecimal totalCost = subtotal.add(gstAmount);

            try (Connection conn = DBConnection.getConnection()) {

                conn.setAutoCommit(false);

                try {
                    String estimateSQL =
                            "INSERT INTO estimates " +
                            "(project_id, prepared_by, material_cost, " +
                            "labour_cost, equipment_cost, other_cost, " +
                            "total_cost, status, estimate_no, " +
                            "estimate_date, valid_until, description, " +
                            "contingency_percent, gst_percent) " +
                            "VALUES (?, ?, ?, 0, 0, 0, ?, 'Draft', ?, ?, ?, ?, ?, ?)";

                    int estimateId;

                    try (PreparedStatement ps = conn.prepareStatement(
                            estimateSQL, Statement.RETURN_GENERATED_KEYS)) {

                        ps.setInt(1, projectId);
                        ps.setInt(2, userId);
                        ps.setBigDecimal(3, materialCost);
                        ps.setBigDecimal(4, totalCost);
                        ps.setString(5, estimateNo);

                        if (estimateDate.isEmpty()) {
                            ps.setDate(6, null);
                        } else {
                            ps.setDate(6, Date.valueOf(estimateDate));
                        }

                        if (validUntil.isEmpty()) {
                            ps.setDate(7, null);
                        } else {
                            ps.setDate(7, Date.valueOf(validUntil));
                        }

                        ps.setString(8, description);
                        ps.setBigDecimal(9, contingency);
                        ps.setBigDecimal(10, gst);

                        ps.executeUpdate();

                        try (ResultSet keys = ps.getGeneratedKeys()) {
                            if (!keys.next()) {
                                throw new Exception(
                                        "Could not create estimate.");
                            }

                            estimateId = keys.getInt(1);
                        }
                    }

                    String itemSQL =
                            "INSERT INTO boq_items " +
                            "(estimate_id, section_name, item_description, " +
                            "specification, unit, quantity, rate, sort_order) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

                    try (PreparedStatement ps = conn.prepareStatement(itemSQL)) {

                        int order = 1;

                        for (JsonElement element : items) {
                            JsonObject item = element.getAsJsonObject();

                            ps.setInt(1, estimateId);
                            ps.setString(2, getText(item, "section"));
                            ps.setString(3, getText(item, "name"));
                            ps.setString(4, getText(item, "specification"));
                            ps.setString(5, getText(item, "unit"));
                            ps.setBigDecimal(6,
                                    getDecimal(item, "quantity"));
                            ps.setBigDecimal(7,
                                    getDecimal(item, "rate"));
                            ps.setInt(8, order++);

                            ps.addBatch();
                        }

                        ps.executeBatch();
                    }

                    conn.commit();

                    JsonObject result = new JsonObject();
                    result.addProperty("message",
                            "Estimate saved successfully.");
                    result.addProperty("estimateId", estimateId);
                    result.addProperty("totalCost", totalCost);

                    response.setContentType("application/json");
                    response.setCharacterEncoding("UTF-8");
                    response.getWriter().write(gson.toJson(result));

                } catch (Exception e) {
                    conn.rollback();
                    throw e;
                } finally {
                    conn.setAutoCommit(true);
                }
            }

        } catch (Exception e) {
            e.printStackTrace();

            sendResponse(response, 500,
                    "Could not save estimate. Check Tomcat logs.");
        }
    }
}
