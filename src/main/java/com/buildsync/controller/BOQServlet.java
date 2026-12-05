
package com.buildsync.controller;

import com.buildsync.database.DBConnection;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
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
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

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

        int estimateId;
        try {
            estimateId = Integer.parseInt(estimateIdParam.trim());
        } catch (NumberFormatException e) {
            sendResponse(response, 400, "Invalid estimate ID.");
            return;
        }

        if (estimateId <= 0) {
            sendResponse(response, 400, "Invalid estimate ID.");
            return;
        }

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

    
    private static final class ValidatedEstimate {
        int estimateId;
        int projectId;
        String estimateNo;
        String estimateDate;
        String validUntil;
        String description;
        BigDecimal contingency;
        BigDecimal gst;
        BigDecimal materialCost;
        BigDecimal totalCost;
        JsonArray items;
    }

    private JsonObject readJsonBody(HttpServletRequest request) throws IOException {
        StringBuilder jsonText = new StringBuilder();
        String line;

        try (BufferedReader reader = request.getReader()) {
            while ((line = reader.readLine()) != null) {
                jsonText.append(line);
            }
        }

        String raw = jsonText.toString().trim();
        if (raw.isEmpty()) {
            return null;
        }

        JsonElement parsed = JsonParser.parseString(raw);
        if (!parsed.isJsonObject()) {
            return null;
        }
        return parsed.getAsJsonObject();
    }

    private int getIntOrInvalid(JsonObject object, String key) {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            return -1;
        }
        try {
            String text = object.get(key).getAsString().trim();
            if (text.isEmpty()) {
                return -1;
            }
            return Integer.parseInt(text);
        } catch (Exception e) {
            return -1;
        }
    }

    private ValidatedEstimate validateRequestData(
            JsonObject data,
            boolean requireEstimateId,
            String queryEstimateId,
            HttpServletResponse response) throws IOException {

        if (data == null) {
            sendResponse(response, 400, "Invalid request data.");
            return null;
        }

        ValidatedEstimate est = new ValidatedEstimate();

        if (requireEstimateId) {
            int id = getIntOrInvalid(data, "estimateId");
            if (id <= 0 && queryEstimateId != null && !queryEstimateId.trim().isEmpty()) {
                try {
                    id = Integer.parseInt(queryEstimateId.trim());
                } catch (NumberFormatException e) {
                    id = -1;
                }
            }
            if (id <= 0) {
                sendResponse(response, 400, "Valid estimate ID is required.");
                return null;
            }
            est.estimateId = id;
        }

        est.projectId = getIntOrInvalid(data, "projectId");
        est.estimateNo = getText(data, "estimateNo");
        est.estimateDate = getText(data, "estimateDate");
        est.validUntil = getText(data, "validUntil");
        est.description = getText(data, "description");

        if (est.projectId <= 0 || (!requireEstimateId && est.estimateNo.isEmpty())) {
            sendResponse(response, 400,
                    "Project and estimate number are required.");
            return null;
        }

        try {
            est.contingency = getDecimal(data, "contingency");
            est.gst = getDecimal(data, "gst");
        } catch (NumberFormatException e) {
            sendResponse(response, 400,
                    "Contingency and GST must be valid numbers.");
            return null;
        }

        if (est.contingency.compareTo(BigDecimal.ZERO) < 0 ||
                est.gst.compareTo(BigDecimal.ZERO) < 0) {
            sendResponse(response, 400,
                    "Contingency and GST cannot be negative.");
            return null;
        }

        try {
            if (!est.estimateDate.isEmpty()) {
                LocalDate.parse(est.estimateDate);
            }
            if (!est.validUntil.isEmpty()) {
                LocalDate.parse(est.validUntil);
            }
        } catch (DateTimeParseException e) {
            sendResponse(response, 400,
                    "Please enter valid estimate dates.");
            return null;
        }

        if (!data.has("items") || !data.get("items").isJsonArray()) {
            sendResponse(response, 400,
                    "Please add at least one BOQ item.");
            return null;
        }

        est.items = data.getAsJsonArray("items");
        if (est.items.size() == 0) {
            sendResponse(response, 400,
                    "Please add at least one BOQ item.");
            return null;
        }

        BigDecimal materialCost = BigDecimal.ZERO;

        for (JsonElement element : est.items) {
            if (!element.isJsonObject()) {
                sendResponse(response, 400,
                        "Please check all BOQ item details.");
                return null;
            }

            JsonObject item = element.getAsJsonObject();

            String name = getText(item, "name");
            String section = getText(item, "section");
            String unit = getText(item, "unit");

            BigDecimal quantity;
            BigDecimal rate;
            try {
                quantity = getDecimal(item, "quantity");
                rate = getDecimal(item, "rate");
            } catch (NumberFormatException e) {
                sendResponse(response, 400,
                        "Please check all BOQ item details.");
                return null;
            }

            if (name.isEmpty() || section.isEmpty() ||
                    unit.isEmpty() ||
                    quantity.compareTo(BigDecimal.ZERO) < 0 ||
                    rate.compareTo(BigDecimal.ZERO) < 0) {

                sendResponse(response, 400,
                        "Please check all BOQ item details.");
                return null;
            }

            materialCost = materialCost.add(quantity.multiply(rate));
        }

        BigDecimal contingencyAmount =
                materialCost.multiply(est.contingency)
                        .divide(new BigDecimal("100"));

        BigDecimal subtotal = materialCost.add(contingencyAmount);

        BigDecimal gstAmount =
                subtotal.multiply(est.gst)
                        .divide(new BigDecimal("100"));

        est.materialCost = materialCost;
        est.totalCost = subtotal.add(gstAmount);
        return est;
    }

    private boolean projectExists(Connection conn, int projectId) throws SQLException {
        String sql = "SELECT 1 FROM projects WHERE project_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, projectId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private void insertBoqItems(Connection conn, int estimateId, JsonArray items)
            throws SQLException {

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
                ps.setBigDecimal(6, getDecimal(item, "quantity"));
                ps.setBigDecimal(7, getDecimal(item, "rate"));
                ps.setInt(8, order++);

                ps.addBatch();
            }

            ps.executeBatch();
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
            JsonObject data = readJsonBody(request);
            ValidatedEstimate est = validateRequestData(data, false, null, response);
            if (est == null) {
                return;
            }

            try (Connection conn = DBConnection.getConnection()) {

                if (!projectExists(conn, est.projectId)) {
                    sendResponse(response, 400, "Selected project does not exist.");
                    return;
                }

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

                        ps.setInt(1, est.projectId);
                        ps.setInt(2, userId);
                        ps.setBigDecimal(3, est.materialCost);
                        ps.setBigDecimal(4, est.totalCost);
                        ps.setString(5, est.estimateNo);

                        if (est.estimateDate.isEmpty()) {
                            ps.setNull(6, Types.DATE);
                        } else {
                            ps.setDate(6, Date.valueOf(est.estimateDate));
                        }

                        if (est.validUntil.isEmpty()) {
                            ps.setNull(7, Types.DATE);
                        } else {
                            ps.setDate(7, Date.valueOf(est.validUntil));
                        }

                        ps.setString(8, est.description);
                        ps.setBigDecimal(9, est.contingency);
                        ps.setBigDecimal(10, est.gst);

                        ps.executeUpdate();

                        try (ResultSet keys = ps.getGeneratedKeys()) {
                            if (!keys.next()) {
                                throw new SQLException(
                                        "Could not create estimate.");
                            }

                            estimateId = keys.getInt(1);
                        }
                    }

                    insertBoqItems(conn, estimateId, est.items);

                    conn.commit();

                    JsonObject result = new JsonObject();
                    result.addProperty("message",
                            "Estimate saved successfully.");
                    result.addProperty("estimateId", estimateId);
                    result.addProperty("estimateNo", est.estimateNo);
                    result.addProperty("totalCost", est.totalCost);

                    response.setStatus(201);
                    response.setContentType("application/json");
                    response.setCharacterEncoding("UTF-8");
                    response.getWriter().write(gson.toJson(result));

                } catch (SQLIntegrityConstraintViolationException e) {
                    conn.rollback();
                    sendResponse(response, 409,
                            "An estimate with this estimate number already exists.");
                } catch (Exception e) {
                    conn.rollback();
                    throw e;
                } finally {
                    conn.setAutoCommit(true);
                }
            }

        } catch (JsonParseException | IllegalStateException e) {
            sendResponse(response, 400, "Invalid JSON request payload.");
        } catch (Exception e) {
            e.printStackTrace();

            sendResponse(response, 500,
                    "Could not save estimate. Check Tomcat logs.");
        }
    }

    @Override
    protected void doPut(
            HttpServletRequest request,
            HttpServletResponse response)
            throws ServletException, IOException {

        request.setCharacterEncoding("UTF-8");

        if (!isLoggedIn(request)) {
            sendResponse(response, 401, "Please login first.");
            return;
        }

        try {
            JsonObject data = readJsonBody(request);
            ValidatedEstimate est = validateRequestData(
                    data, true, request.getParameter("estimateId"), response);
            if (est == null) {
                return;
            }

            try (Connection conn = DBConnection.getConnection()) {

                if (!projectExists(conn, est.projectId)) {
                    sendResponse(response, 400, "Selected project does not exist.");
                    return;
                }

                conn.setAutoCommit(false);

                try {
                    String existingEstimateNo = null;
                    String checkSQL =
                            "SELECT estimate_no FROM estimates WHERE estimate_id = ?";

                    try (PreparedStatement ps = conn.prepareStatement(checkSQL)) {
                        ps.setInt(1, est.estimateId);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (!rs.next()) {
                                conn.rollback();
                                sendResponse(response, 404, "Estimate not found.");
                                return;
                            }
                            existingEstimateNo = rs.getString("estimate_no");
                        }
                    }

                    if (!est.estimateNo.isEmpty()
                            && existingEstimateNo != null
                            && !est.estimateNo.equals(existingEstimateNo)) {
                        String dupSQL =
                                "SELECT 1 FROM estimates WHERE estimate_no = ? AND estimate_id <> ?";
                        try (PreparedStatement ps = conn.prepareStatement(dupSQL)) {
                            ps.setString(1, est.estimateNo);
                            ps.setInt(2, est.estimateId);
                            try (ResultSet rs = ps.executeQuery()) {
                                if (rs.next()) {
                                    conn.rollback();
                                    sendResponse(response, 409,
                                            "An estimate with this estimate number already exists.");
                                    return;
                                }
                            }
                        }
                    }

                    String updateSQL =
                            "UPDATE estimates SET " +
                            "project_id = ?, material_cost = ?, total_cost = ?, " +
                            "estimate_date = ?, valid_until = ?, description = ?, " +
                            "contingency_percent = ?, gst_percent = ? " +
                            "WHERE estimate_id = ?";

                    try (PreparedStatement ps = conn.prepareStatement(updateSQL)) {
                        ps.setInt(1, est.projectId);
                        ps.setBigDecimal(2, est.materialCost);
                        ps.setBigDecimal(3, est.totalCost);

                        if (est.estimateDate.isEmpty()) {
                            ps.setNull(4, Types.DATE);
                        } else {
                            ps.setDate(4, Date.valueOf(est.estimateDate));
                        }

                        if (est.validUntil.isEmpty()) {
                            ps.setNull(5, Types.DATE);
                        } else {
                            ps.setDate(5, Date.valueOf(est.validUntil));
                        }

                        ps.setString(6, est.description);
                        ps.setBigDecimal(7, est.contingency);
                        ps.setBigDecimal(8, est.gst);
                        ps.setInt(9, est.estimateId);

                        ps.executeUpdate();
                    }

                    String deleteItemsSQL =
                            "DELETE FROM boq_items WHERE estimate_id = ?";
                    try (PreparedStatement ps = conn.prepareStatement(deleteItemsSQL)) {
                        ps.setInt(1, est.estimateId);
                        ps.executeUpdate();
                    }

                    insertBoqItems(conn, est.estimateId, est.items);

                    conn.commit();

                    JsonObject result = new JsonObject();
                    result.addProperty("message",
                            "Estimate updated successfully.");
                    result.addProperty("estimateId", est.estimateId);
                    result.addProperty("estimateNo", existingEstimateNo);
                    result.addProperty("totalCost", est.totalCost);

                    response.setStatus(200);
                    response.setContentType("application/json");
                    response.setCharacterEncoding("UTF-8");
                    response.getWriter().write(gson.toJson(result));

                } catch (SQLIntegrityConstraintViolationException e) {
                    conn.rollback();
                    sendResponse(response, 409,
                            "Estimate update violated a database constraint.");
                } catch (Exception e) {
                    conn.rollback();
                    throw e;
                } finally {
                    conn.setAutoCommit(true);
                }
            }

        } catch (JsonParseException | IllegalStateException e) {
            sendResponse(response, 400, "Invalid JSON request payload.");
        } catch (Exception e) {
            e.printStackTrace();

            sendResponse(response, 500,
                    "Could not update estimate. Check Tomcat logs.");
        }
    }
}
