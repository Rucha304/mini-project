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

import java.io.BufferedReader;
import java.io.IOException;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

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
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        JsonObject result = new JsonObject();
        result.addProperty("message", message);
        response.getWriter().write(gson.toJson(result));
    }

    private JsonObject readJsonObject(HttpServletRequest request) throws IOException {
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

    private int getIntOrInvalid(JsonObject data, String key) {
        String raw = getString(data, key);
        if (raw.isEmpty()) {
            return -1;
        }
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private BigDecimal getBigDecimalOrNull(JsonObject data, String key, BigDecimal defaultVal) {
        if (!data.has(key) || data.get(key).isJsonNull()) {
            return defaultVal;
        }
        String raw = data.get(key).getAsString().trim();
        if (raw.isEmpty()) {
            return defaultVal;
        }
        return new BigDecimal(raw);
    }

    private boolean isValidStatus(String status) {
        return "Draft".equals(status)
                || "Issued".equals(status)
                || "Partially Paid".equals(status)
                || "Paid".equals(status)
                || "Overdue".equals(status)
                || "Cancelled".equals(status);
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

        request.setCharacterEncoding("UTF-8");
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        if (!isLoggedIn(request)) {
            sendResponse(response, 401, "Please login first.");
            return;
        }

        try {
            JsonObject data = readJsonObject(request);
            if (data == null) {
                sendResponse(response, 400, "Invalid request data.");
                return;
            }

            String invoiceNumber = getString(data, "invoiceNumber");
            int projectId = getIntOrInvalid(data, "projectId");
            String invoiceDate = getString(data, "invoiceDate");
            String dueDate = getString(data, "dueDate");
            String status = getString(data, "status");

            BigDecimal totalAmount;
            BigDecimal paidAmount;
            try {
                totalAmount = getBigDecimalOrNull(data, "totalAmount", null);
                paidAmount = getBigDecimalOrNull(data, "paidAmount", BigDecimal.ZERO);
            } catch (NumberFormatException e) {
                sendResponse(response, 400, "Please enter valid invoice amounts.");
                return;
            }

            if (invoiceNumber.isEmpty()
                    || projectId <= 0
                    || invoiceDate.isEmpty()
                    || totalAmount == null
                    || totalAmount.compareTo(BigDecimal.ZERO) <= 0
                    || paidAmount.compareTo(BigDecimal.ZERO) < 0) {
                sendResponse(response, 400, "Please enter valid invoice details.");
                return;
            }

            if (!isValidStatus(status)) {
                sendResponse(response, 400, "Invalid invoice status.");
                return;
            }

            // Reconcile with payments ledger: a new invoice has no payment rows yet
            if (paidAmount.compareTo(BigDecimal.ZERO) != 0) {
                sendResponse(response, 400,
                        "New invoices must start with a paid amount of 0. Record payments from the Payments module.");
                return;
            }

            if ("Paid".equals(status) || "Partially Paid".equals(status)) {
                sendResponse(response, 400,
                        "Cannot create an invoice as " + status
                                + " without recorded payments. Create it as Draft or Issued and record payments in the Payments module.");
                return;
            }

            try {
                LocalDate.parse(invoiceDate);
                if (!dueDate.isEmpty()) {
                    LocalDate.parse(dueDate);
                }
            } catch (DateTimeParseException e) {
                sendResponse(response, 400, "Please enter valid invoice dates.");
                return;
            }

            if ("Overdue".equals(status)) {
                if (dueDate.isEmpty()
                        || !LocalDate.parse(dueDate).isBefore(LocalDate.now())) {
                    sendResponse(response, 400,
                            "Overdue invoices must have a past due date.");
                    return;
                }
            }

            int userId = Integer.parseInt(
                    String.valueOf(request.getSession(false)
                            .getAttribute("userId")));

            String sql =
                "INSERT INTO invoices " +
                "(invoice_number, project_id, estimate_id, created_by, " +
                "invoice_date, due_date, total_amount, paid_amount, status) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";

            try (Connection conn = DBConnection.getConnection()) {

                try (PreparedStatement projCheck = conn.prepareStatement(
                        "SELECT 1 FROM projects WHERE project_id = ?")) {
                    projCheck.setInt(1, projectId);
                    try (ResultSet prs = projCheck.executeQuery()) {
                        if (!prs.next()) {
                            sendResponse(response, 400, "Selected project not found.");
                            return;
                        }
                    }
                }

                try (PreparedStatement ps = conn.prepareStatement(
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
                    ps.setBigDecimal(8, BigDecimal.ZERO);
                    ps.setString(9, status);

                    ps.executeUpdate();

                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (keys.next()) {
                            JsonObject result = new JsonObject();
                            result.addProperty("message", "Invoice saved successfully.");
                            result.addProperty("invoiceId", keys.getInt(1));

                            response.setStatus(201);
                            response.getWriter().write(gson.toJson(result));
                            return;
                        }
                    }
                }
            }

            sendResponse(response, 500, "Invoice could not be saved.");

        } catch (SQLIntegrityConstraintViolationException e) {
            sendResponse(response, 409,
                    "An invoice with this invoice number already exists.");
        } catch (JsonParseException | IllegalStateException e) {
            sendResponse(response, 400, "Invalid JSON request payload.");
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

        request.setCharacterEncoding("UTF-8");
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        if (!isLoggedIn(request)) {
            sendResponse(response, 401, "Please login first.");
            return;
        }

        try {
            JsonObject data = readJsonObject(request);
            if (data == null) {
                sendResponse(response, 400, "Invalid request data.");
                return;
            }

            int invoiceId = getIntOrInvalid(data, "invoiceId");
            String invoiceNumber = getString(data, "invoiceNumber");
            int projectId = getIntOrInvalid(data, "projectId");
            String invoiceDate = getString(data, "invoiceDate");
            String dueDate = getString(data, "dueDate");
            String status = getString(data, "status");

            BigDecimal totalAmount;
            BigDecimal paidAmount;
            try {
                totalAmount = getBigDecimalOrNull(data, "totalAmount", null);
                paidAmount = getBigDecimalOrNull(data, "paidAmount", null);
            } catch (NumberFormatException e) {
                sendResponse(response, 400, "Please enter valid invoice amounts.");
                return;
            }

            if (invoiceId <= 0 || invoiceNumber.isEmpty() || projectId <= 0
                    || invoiceDate.isEmpty()
                    || totalAmount == null
                    || totalAmount.compareTo(BigDecimal.ZERO) <= 0
                    || (paidAmount != null && paidAmount.compareTo(BigDecimal.ZERO) < 0)) {
                sendResponse(response, 400, "Please enter valid invoice details.");
                return;
            }

            if (!isValidStatus(status)) {
                sendResponse(response, 400, "Invalid invoice status.");
                return;
            }

            try {
                LocalDate.parse(invoiceDate);
                if (!dueDate.isEmpty()) {
                    LocalDate.parse(dueDate);
                }
            } catch (DateTimeParseException e) {
                sendResponse(response, 400, "Please enter valid invoice dates.");
                return;
            }

            String sql = "UPDATE invoices SET invoice_number=?, project_id=?, "
                    + "invoice_date=?, due_date=?, total_amount=?, "
                    + "paid_amount=?, status=? WHERE invoice_id=?";

            try (Connection conn = DBConnection.getConnection()) {
                conn.setAutoCommit(false);

                try {
                    // Lock the invoice row to keep reconciliation atomic with concurrent payments
                    try (PreparedStatement lockPs = conn.prepareStatement(
                            "SELECT invoice_id FROM invoices WHERE invoice_id = ? FOR UPDATE")) {
                        lockPs.setInt(1, invoiceId);
                        try (ResultSet lrs = lockPs.executeQuery()) {
                            if (!lrs.next()) {
                                conn.rollback();
                                sendResponse(response, 404, "Invoice not found.");
                                return;
                            }
                        }
                    }

                    try (PreparedStatement projCheck = conn.prepareStatement(
                            "SELECT 1 FROM projects WHERE project_id = ?")) {
                        projCheck.setInt(1, projectId);
                        try (ResultSet prs = projCheck.executeQuery()) {
                            if (!prs.next()) {
                                conn.rollback();
                                sendResponse(response, 400, "Selected project not found.");
                                return;
                            }
                        }
                    }

                    // Authoritative sum from payments ledger
                    BigDecimal recordedPayments = BigDecimal.ZERO;
                    try (PreparedStatement payCheck = conn.prepareStatement(
                            "SELECT COALESCE(SUM(amount), 0) FROM payments WHERE invoice_id = ?")) {
                        payCheck.setInt(1, invoiceId);
                        try (ResultSet payRs = payCheck.executeQuery()) {
                            if (payRs.next() && payRs.getBigDecimal(1) != null) {
                                recordedPayments = payRs.getBigDecimal(1);
                            }
                        }
                    }

                    // If client omitted paidAmount, reconcile to recordedPayments; if supplied, must match ledger
                    BigDecimal effectivePaid = paidAmount == null ? recordedPayments : paidAmount;

                    if (effectivePaid.compareTo(recordedPayments) != 0) {
                        conn.rollback();
                        sendResponse(response, 409,
                                "Paid amount must match recorded payments (₹ "
                                        + recordedPayments.toPlainString()
                                        + "). Record or reverse payments in the Payments module.");
                        return;
                    }

                    if (totalAmount.compareTo(recordedPayments) < 0) {
                        conn.rollback();
                        sendResponse(response, 409,
                                "Total amount cannot be less than recorded payments (₹ "
                                        + recordedPayments.toPlainString() + ").");
                        return;
                    }

                    // Validate status against reconciled ledger amounts
                    if ("Paid".equals(status) && recordedPayments.compareTo(totalAmount) != 0) {
                        conn.rollback();
                        sendResponse(response, 400,
                                "Paid invoices must have recorded payments equal to the total amount.");
                        return;
                    }

                    if ("Partially Paid".equals(status)
                            && (recordedPayments.compareTo(BigDecimal.ZERO) <= 0
                            || recordedPayments.compareTo(totalAmount) >= 0)) {
                        conn.rollback();
                        sendResponse(response, 400,
                                "Partially Paid requires recorded payments between zero and the total amount.");
                        return;
                    }

                    if (("Draft".equals(status) || "Issued".equals(status) || "Cancelled".equals(status))
                            && recordedPayments.compareTo(BigDecimal.ZERO) != 0) {
                        conn.rollback();
                        sendResponse(response, 409,
                                "Invoices with recorded payments cannot be set to " + status
                                        + ". Reverse recorded payments first.");
                        return;
                    }

                    if ("Overdue".equals(status)
                            && (dueDate.isEmpty()
                            || !LocalDate.parse(dueDate).isBefore(LocalDate.now())
                            || recordedPayments.compareTo(totalAmount) >= 0)) {
                        conn.rollback();
                        sendResponse(response, 400, "Invalid overdue invoice details.");
                        return;
                    }

                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        ps.setString(1, invoiceNumber);
                        ps.setInt(2, projectId);
                        ps.setDate(3, java.sql.Date.valueOf(invoiceDate));

                        if (dueDate.isEmpty()) {
                            ps.setNull(4, Types.DATE);
                        } else {
                            ps.setDate(4, java.sql.Date.valueOf(dueDate));
                        }

                        ps.setBigDecimal(5, totalAmount);
                        ps.setBigDecimal(6, recordedPayments);
                        ps.setString(7, status);
                        ps.setInt(8, invoiceId);
                        ps.executeUpdate();
                    }

                    conn.commit();

                } catch (SQLIntegrityConstraintViolationException e) {
                    conn.rollback();
                    sendResponse(response, 409,
                            "An invoice with this invoice number already exists.");
                    return;
                } catch (Exception e) {
                    conn.rollback();
                    throw e;
                } finally {
                    conn.setAutoCommit(true);
                }
            }

            sendResponse(response, 200, "Invoice updated successfully.");

        } catch (JsonParseException | IllegalStateException e) {
            sendResponse(response, 400, "Invalid JSON request payload.");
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

        int invoiceId;
        try {
            String rawId = request.getParameter("id");
            invoiceId = rawId == null ? -1 : Integer.parseInt(rawId.trim());
        } catch (NumberFormatException e) {
            invoiceId = -1;
        }

        if (invoiceId <= 0) {
            sendResponse(response, 400, "Invalid invoice ID.");
            return;
        }

        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);

            try {
                try (PreparedStatement lockPs = conn.prepareStatement(
                        "SELECT invoice_id FROM invoices WHERE invoice_id = ? FOR UPDATE")) {
                    lockPs.setInt(1, invoiceId);
                    try (ResultSet lrs = lockPs.executeQuery()) {
                        if (!lrs.next()) {
                            conn.rollback();
                            sendResponse(response, 404, "Invoice not found.");
                            return;
                        }
                    }
                }

                String checkSql =
                        "SELECT COUNT(*) FROM payments WHERE invoice_id = ?";

                try (PreparedStatement checkPs = conn.prepareStatement(checkSql)) {
                    checkPs.setInt(1, invoiceId);
                    try (ResultSet rs = checkPs.executeQuery()) {
                        if (rs.next() && rs.getInt(1) > 0) {
                            conn.rollback();
                            sendResponse(response, 409,
                                    "This invoice has payment records and cannot be deleted.");
                            return;
                        }
                    }
                }

                String deleteSql =
                        "DELETE FROM invoices WHERE invoice_id = ?";

                try (PreparedStatement deletePs = conn.prepareStatement(deleteSql)) {
                    deletePs.setInt(1, invoiceId);
                    deletePs.executeUpdate();
                }

                conn.commit();

            } catch (Exception e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }

            sendResponse(response, 200, "Invoice deleted successfully.");

        } catch (Exception e) {
            e.printStackTrace();
            sendResponse(response, 500, "Could not delete invoice.");
        }
    }
}
