
package com.buildsync.controller;

import com.buildsync.database.DBConnection;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import java.io.BufferedReader;
import java.time.LocalDate;
import java.io.IOException;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Types;

@WebServlet("/invoices-data")
public class InvoiceServlet extends HttpServlet {

    private final Gson gson = new Gson();

    private boolean isLoggedIn(HttpServletRequest request) {
        return request.getSession(false) != null
                && request.getSession(false).getAttribute("userId") != null;
    }

    private void sendResponse(HttpServletResponse response,
                              int status, String message) throws IOException {
        response.setStatus(status);
        JsonObject result = new JsonObject();
        result.addProperty("message", message);
        response.getWriter().write(gson.toJson(result));
    }

    @Override
    protected void doGet(HttpServletRequest request,
                         HttpServletResponse response)
            throws ServletException, IOException {

        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        if (!isLoggedIn(request)) {
            sendResponse(response, 401, "Please login first.");
            return;
        }

        String sql =
            "SELECT i.invoice_id, i.invoice_number, i.project_id, " +
            "i.estimate_id, i.invoice_date, i.due_date, " +
            "i.total_amount, i.paid_amount, i.status, " +
            "p.project_name, c.client_name " +
            "FROM invoices i " +
            "JOIN projects p ON i.project_id = p.project_id " +
            "JOIN clients c ON p.client_id = c.client_id " +
            "ORDER BY i.invoice_id DESC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            com.google.gson.JsonArray invoices =
                    new com.google.gson.JsonArray();

            while (rs.next()) {
                JsonObject invoice = new JsonObject();

                invoice.addProperty("invoiceId", rs.getInt("invoice_id"));
                invoice.addProperty("invoiceNumber",
                        rs.getString("invoice_number"));
                invoice.addProperty("projectId", rs.getInt("project_id"));

                int estimateId = rs.getInt("estimate_id");
                if (rs.wasNull()) {
                    invoice.add("estimateId", null);
                } else {
                    invoice.addProperty("estimateId", estimateId);
                }

                invoice.addProperty("projectName",
                        rs.getString("project_name"));
                invoice.addProperty("clientName",
                        rs.getString("client_name"));
                invoice.addProperty("invoiceDate",
                        rs.getString("invoice_date"));
                invoice.addProperty("dueDate",
                        rs.getString("due_date"));
                invoice.addProperty("totalAmount",
                        rs.getBigDecimal("total_amount"));
                invoice.addProperty("paidAmount",
                        rs.getBigDecimal("paid_amount"));
                invoice.addProperty("status",
                        rs.getString("status"));

                invoices.add(invoice);
            }

            response.getWriter().write(gson.toJson(invoices));

        } catch (Exception e) {
            e.printStackTrace();
            sendResponse(response, 500, "Could not retrieve invoices.");
        }
    }

    
@Override
protected void doPost(HttpServletRequest request,
                      HttpServletResponse response)
        throws ServletException, IOException {

    response.setContentType("application/json");
    response.setCharacterEncoding("UTF-8");

    if (!isLoggedIn(request)) {
        sendResponse(response, 401, "Please login first.");
        return;
    }

    try {
        StringBuilder body = new StringBuilder();

        try (BufferedReader reader = request.getReader()) {
            String line;
            while ((line = reader.readLine()) != null) {
                body.append(line);
            }
        }

        JsonObject data = JsonParser.parseString(body.toString())
                .getAsJsonObject();

        String invoiceNumber = data.get("invoiceNumber").getAsString().trim();
        int projectId = data.get("projectId").getAsInt();
        String invoiceDate = data.get("invoiceDate").getAsString();
        String dueDate = data.has("dueDate")
                && !data.get("dueDate").isJsonNull()
                ? data.get("dueDate").getAsString() : "";

        BigDecimal totalAmount =
                data.get("totalAmount").getAsBigDecimal();

        BigDecimal paidAmount =
                data.get("paidAmount").getAsBigDecimal();

        String status = data.get("status").getAsString();

        // Basic validation
        if (invoiceNumber.isEmpty()
                || projectId <= 0
                || invoiceDate.isEmpty()
                || totalAmount.compareTo(BigDecimal.ZERO) <= 0
                || paidAmount.compareTo(BigDecimal.ZERO) < 0
                || paidAmount.compareTo(totalAmount) > 0) {

            sendResponse(response, 400,
                    "Please enter valid invoice details.");
            return;
        }

        // Validate status
        if (!status.equals("Draft")
                && !status.equals("Issued")
                && !status.equals("Partially Paid")
                && !status.equals("Paid")
                && !status.equals("Overdue")
                && !status.equals("Cancelled")) {

            sendResponse(response, 400, "Invalid invoice status.");
            return;
        }

        // Validate payment and status consistency
        if (status.equals("Paid")
                && paidAmount.compareTo(totalAmount) != 0) {

            sendResponse(response, 400,
                    "Paid invoices must have the full amount paid.");
            return;
        }

        if (status.equals("Partially Paid")
                && (paidAmount.compareTo(BigDecimal.ZERO) <= 0
                || paidAmount.compareTo(totalAmount) >= 0)) {

            sendResponse(response, 400,
                    "Partially Paid requires an amount between zero and the total.");
            return;
        }

        if ((status.equals("Draft")
                || status.equals("Issued")
                || status.equals("Cancelled"))
                && paidAmount.compareTo(BigDecimal.ZERO) != 0) {

            sendResponse(response, 400,
                    "This status requires a paid amount of zero.");
            return;
        }

        // Overdue requires a past due date
        if (status.equals("Overdue")) {
            if (dueDate.isEmpty()
                    || !LocalDate.parse(dueDate).isBefore(LocalDate.now())) {

                sendResponse(response, 400,
                        "Overdue invoices must have a past due date.");
                return;
            }

            if (paidAmount.compareTo(totalAmount) >= 0) {
                sendResponse(response, 400,
                        "A fully paid invoice cannot be overdue.");
                return;
            }
        }

        // Validate dates
        LocalDate.parse(invoiceDate);

        if (!dueDate.isEmpty()) {
            LocalDate.parse(dueDate);
        }

        int userId = Integer.parseInt(
                String.valueOf(request.getSession(false)
                        .getAttribute("userId")));

        String sql =
            "INSERT INTO invoices " +
            "(invoice_number, project_id, estimate_id, created_by, " +
            "invoice_date, due_date, total_amount, paid_amount, status) " +
            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     sql, PreparedStatement.RETURN_GENERATED_KEYS)) {

            ps.setString(1, invoiceNumber);
            ps.setInt(2, projectId);
            ps.setNull(3, Types.INTEGER);
            ps.setInt(4, userId);

            ps.setDate(5, java.sql.Date.valueOf(invoiceDate));

            if (dueDate.isEmpty()) {
                ps.setNull(6, Types.DATE);
            } else {
                ps.setDate(6, java.sql.Date.valueOf(dueDate));
            }

            ps.setBigDecimal(7, totalAmount);
            ps.setBigDecimal(8, paidAmount);
            ps.setString(9, status);

            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    JsonObject result = new JsonObject();

                    result.addProperty(
                            "message", "Invoice saved successfully.");

                    result.addProperty("invoiceId", keys.getInt(1));

                    response.setStatus(201);
                    response.getWriter().write(gson.toJson(result));
                    return;
                }
            }
        }

        sendResponse(response, 500, "Invoice could not be saved.");

    } catch (Exception e) {
        e.printStackTrace();
        sendResponse(response, 500,
                "Could not save invoice. Check invoice details.");
    }
}

@Override
protected void doPut(HttpServletRequest request,
                     HttpServletResponse response)
        throws ServletException, IOException {

    response.setContentType("application/json");
    response.setCharacterEncoding("UTF-8");

    if (!isLoggedIn(request)) {
        sendResponse(response, 401, "Please login first.");
        return;
    }

    try {
        StringBuilder body = new StringBuilder();

        try (BufferedReader reader = request.getReader()) {
            String line;
            while ((line = reader.readLine()) != null) {
                body.append(line);
            }
        }

        JsonObject data = JsonParser.parseString(body.toString())
                .getAsJsonObject();

        int invoiceId = data.get("invoiceId").getAsInt();
        String invoiceNumber = data.get("invoiceNumber").getAsString().trim();
        int projectId = data.get("projectId").getAsInt();
        String invoiceDate = data.get("invoiceDate").getAsString();
        String dueDate = data.has("dueDate")
                && !data.get("dueDate").isJsonNull()
                ? data.get("dueDate").getAsString().trim() : "";
        BigDecimal totalAmount = data.get("totalAmount").getAsBigDecimal();
        BigDecimal paidAmount = data.get("paidAmount").getAsBigDecimal();
        String status = data.get("status").getAsString();

        if (invoiceId <= 0 || invoiceNumber.isEmpty() || projectId <= 0
                || invoiceDate.isEmpty()
                || totalAmount.compareTo(BigDecimal.ZERO) <= 0
                || paidAmount.compareTo(BigDecimal.ZERO) < 0
                || paidAmount.compareTo(totalAmount) > 0) {
            sendResponse(response, 400, "Please enter valid invoice details.");
            return;
        }

        if (!status.equals("Draft") && !status.equals("Issued")
                && !status.equals("Partially Paid") && !status.equals("Paid")
                && !status.equals("Overdue") && !status.equals("Cancelled")) {
            sendResponse(response, 400, "Invalid invoice status.");
            return;
        }

        if (status.equals("Paid")
                && paidAmount.compareTo(totalAmount) != 0) {
            sendResponse(response, 400, "Paid invoices must have the full amount paid.");
            return;
        }

        if (status.equals("Partially Paid")
                && (paidAmount.compareTo(BigDecimal.ZERO) <= 0
                || paidAmount.compareTo(totalAmount) >= 0)) {
            sendResponse(response, 400, "Partially Paid requires an amount between zero and the total.");
            return;
        }

        if ((status.equals("Draft") || status.equals("Issued")
                || status.equals("Cancelled"))
                && paidAmount.compareTo(BigDecimal.ZERO) != 0) {
            sendResponse(response, 400, "This status requires a paid amount of zero.");
            return;
        }

        LocalDate.parse(invoiceDate);

        if (!dueDate.isEmpty()) {
            LocalDate.parse(dueDate);
        }

        if (status.equals("Overdue")
                && (dueDate.isEmpty()
                || !LocalDate.parse(dueDate).isBefore(LocalDate.now())
                || paidAmount.compareTo(totalAmount) >= 0)) {
            sendResponse(response, 400, "Invalid overdue invoice details.");
            return;
        }

        String sql = "UPDATE invoices SET invoice_number=?, project_id=?, "
                + "invoice_date=?, due_date=?, total_amount=?, "
                + "paid_amount=?, status=? WHERE invoice_id=?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, invoiceNumber);
            ps.setInt(2, projectId);
            ps.setDate(3, java.sql.Date.valueOf(invoiceDate));

            if (dueDate.isEmpty()) {
                ps.setNull(4, Types.DATE);
            } else {
                ps.setDate(4, java.sql.Date.valueOf(dueDate));
            }

            ps.setBigDecimal(5, totalAmount);
            ps.setBigDecimal(6, paidAmount);
            ps.setString(7, status);
            ps.setInt(8, invoiceId);

            int updated = ps.executeUpdate();

            if (updated == 0) {
                sendResponse(response, 404, "Invoice not found.");
                return;
            }
        }

        sendResponse(response, 200, "Invoice updated successfully.");

    } catch (Exception e) {
        e.printStackTrace();
        sendResponse(response, 500, "Could not update invoice. Check invoice details.");
    }
}

@Override
protected void doDelete(HttpServletRequest request,
                        HttpServletResponse response)
        throws ServletException, IOException {

    response.setContentType("application/json");
    response.setCharacterEncoding("UTF-8");

    if (!isLoggedIn(request)) {
        sendResponse(response, 401, "Please login first.");
        return;
    }

    try {
        int invoiceId = Integer.parseInt(request.getParameter("id"));

        if (invoiceId <= 0) {
            sendResponse(response, 400, "Invalid invoice ID.");
            return;
        }

        try (Connection conn = DBConnection.getConnection()) {

            // Check whether payments exist for this invoice
            String checkSql =
                    "SELECT COUNT(*) FROM payments WHERE invoice_id = ?";

            try (PreparedStatement checkPs =
                         conn.prepareStatement(checkSql)) {

                checkPs.setInt(1, invoiceId);

                try (ResultSet rs = checkPs.executeQuery()) {
                    if (rs.next() && rs.getInt(1) > 0) {
                        sendResponse(response, 409,
                                "This invoice has payment records and cannot be deleted.");
                        return;
                    }
                }
            }

            // Delete invoice only if no payments exist
            String deleteSql =
                    "DELETE FROM invoices WHERE invoice_id = ?";

            try (PreparedStatement deletePs =
                         conn.prepareStatement(deleteSql)) {

                deletePs.setInt(1, invoiceId);

                int deleted = deletePs.executeUpdate();

                if (deleted == 0) {
                    sendResponse(response, 404, "Invoice not found.");
                    return;
                }
            }
        }

        sendResponse(response, 200, "Invoice deleted successfully.");

    } catch (Exception e) {
        e.printStackTrace();
        sendResponse(response, 500, "Could not delete invoice.");
    }
}
}