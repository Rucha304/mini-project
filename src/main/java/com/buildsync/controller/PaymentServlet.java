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
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@WebServlet("/payments-data")
public class PaymentServlet extends HttpServlet {

    private static final Set<String> ALLOWED_METHODS = Set.of(
            "Cash", "Bank Transfer", "Cheque", "UPI", "Other"
    );

    private static final String BASE_PAYMENT_SELECT =
            "SELECT pay.payment_id, pay.invoice_id, pay.recorded_by, pay.payment_date, " +
            "pay.amount, pay.payment_method, pay.transaction_reference, pay.notes, pay.created_at, " +
            "i.invoice_number, i.total_amount AS invoice_total, i.paid_amount AS invoice_paid, " +
            "i.status AS invoice_status, i.due_date AS invoice_due_date, " +
            "p.project_id, p.project_name, c.client_id, c.client_name, " +
            "u.full_name AS recorded_by_name " +
            "FROM payments pay " +
            "INNER JOIN invoices i ON pay.invoice_id = i.invoice_id " +
            "INNER JOIN projects p ON i.project_id = p.project_id " +
            "INNER JOIN clients c ON p.client_id = c.client_id " +
            "LEFT JOIN users u ON pay.recorded_by = u.user_id ";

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

    private Map<String, Object> mapPaymentRow(ResultSet rs) throws SQLException {
        Map<String, Object> pay = new LinkedHashMap<>();
        pay.put("paymentId", rs.getInt("payment_id"));
        pay.put("invoiceId", rs.getInt("invoice_id"));
        pay.put("invoiceNumber", rs.getString("invoice_number"));
        pay.put("projectId", rs.getInt("project_id"));
        pay.put("projectName", rs.getString("project_name"));
        pay.put("clientId", rs.getInt("client_id"));
        pay.put("clientName", rs.getString("client_name"));

        Date paymentDate = rs.getDate("payment_date");
        pay.put("paymentDate", paymentDate == null ? "" : paymentDate.toString());

        BigDecimal amount = rs.getBigDecimal("amount");
        BigDecimal invoiceTotal = rs.getBigDecimal("invoice_total");
        BigDecimal invoicePaid = rs.getBigDecimal("invoice_paid");
        BigDecimal invoiceBalance = invoiceTotal.subtract(invoicePaid).max(BigDecimal.ZERO);

        pay.put("amount", amount);
        pay.put("paymentMethod", rs.getString("payment_method"));
        pay.put("transactionReference",
                rs.getString("transaction_reference") == null ? "" : rs.getString("transaction_reference"));
        pay.put("notes", rs.getString("notes") == null ? "" : rs.getString("notes"));

        int recordedBy = rs.getInt("recorded_by");
        pay.put("recordedBy", rs.wasNull() ? null : recordedBy);
        pay.put("recordedByName",
                rs.getString("recorded_by_name") == null ? "System" : rs.getString("recorded_by_name"));

        pay.put("invoiceTotal", invoiceTotal);
        pay.put("invoicePaid", invoicePaid);
        pay.put("invoiceBalance", invoiceBalance);
        pay.put("invoiceStatus", rs.getString("invoice_status"));

        Date dueDate = rs.getDate("invoice_due_date");
        pay.put("invoiceDueDate", dueDate == null ? "" : dueDate.toString());

        Timestamp createdAt = rs.getTimestamp("created_at");
        pay.put("createdAt", createdAt == null ? "" : createdAt.toString());
        return pay;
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
            int paymentId = parsePositiveInt(idParam);
            if (paymentId <= 0) {
                sendJsonMessage(response, 400, false, "Invalid payment ID.");
                return;
            }
            getPaymentById(paymentId, response);
            return;
        }

        String invoiceIdParam = request.getParameter("invoiceId");
        if (invoiceIdParam != null && !invoiceIdParam.trim().isEmpty()) {
            int invoiceId = parsePositiveInt(invoiceIdParam);
            if (invoiceId <= 0) {
                sendJsonMessage(response, 400, false, "Invalid invoice ID.");
                return;
            }
            getPaymentsByInvoice(invoiceId, response);
            return;
        }

        getAllPayments(response);
    }

    private void getAllPayments(HttpServletResponse response) throws IOException {
        String sql = BASE_PAYMENT_SELECT + "ORDER BY pay.payment_date DESC, pay.payment_id DESC";
        List<Map<String, Object>> payments = new ArrayList<>();

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                payments.add(mapPaymentRow(rs));
            }
            response.getWriter().write(gson.toJson(payments));

        } catch (SQLException e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not retrieve payments.");
        }
    }

    private void getPaymentById(int paymentId, HttpServletResponse response) throws IOException {
        String sql = BASE_PAYMENT_SELECT + "WHERE pay.payment_id = ?";

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, paymentId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    sendJsonMessage(response, 404, false, "Payment not found.");
                    return;
                }
                response.getWriter().write(gson.toJson(mapPaymentRow(rs)));
            }
        } catch (SQLException e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not retrieve payment details.");
        }
    }

    private void getPaymentsByInvoice(int invoiceId, HttpServletResponse response) throws IOException {
        String sql = BASE_PAYMENT_SELECT + "WHERE pay.invoice_id = ? ORDER BY pay.payment_date DESC, pay.payment_id DESC";
        List<Map<String, Object>> payments = new ArrayList<>();

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, invoiceId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    payments.add(mapPaymentRow(rs));
                }
            }
            response.getWriter().write(gson.toJson(payments));
        } catch (SQLException e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not retrieve invoice payments.");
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

        HttpSession session = request.getSession(false);
        int userId = ((Number) session.getAttribute("userId")).intValue();

        try {
            JsonObject data = readJsonBody(request);
            if (data == null) {
                sendJsonMessage(response, 400, false, "Invalid request data.");
                return;
            }

            int invoiceId = parsePositiveInt(getString(data, "invoiceId"));
            String paymentDateText = getString(data, "paymentDate");
            String amountText = getString(data, "amount");
            String paymentMethod = getString(data, "paymentMethod");
            String reference = getString(data, "transactionReference");
            String notes = getString(data, "notes");

            if (invoiceId <= 0) {
                sendJsonMessage(response, 400, false, "Please select a valid invoice.");
                return;
            }

            if (paymentDateText.isBlank()) {
                sendJsonMessage(response, 400, false, "Payment date is required.");
                return;
            }

            LocalDate paymentDate;
            try {
                paymentDate = LocalDate.parse(paymentDateText);
            } catch (DateTimeParseException e) {
                sendJsonMessage(response, 400, false, "Please enter a valid payment date.");
                return;
            }

            BigDecimal amount;
            try {
                amount = new BigDecimal(amountText);
            } catch (NumberFormatException e) {
                sendJsonMessage(response, 400, false, "Please enter a valid payment amount.");
                return;
            }

            if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                sendJsonMessage(response, 400, false, "Payment amount must be greater than zero.");
                return;
            }

            if (paymentMethod.isBlank()) {
                paymentMethod = "Other";
            }
            if (!ALLOWED_METHODS.contains(paymentMethod)) {
                sendJsonMessage(response, 400, false, "Invalid payment method.");
                return;
            }

            if (reference.length() > 100) {
                sendJsonMessage(response, 400, false, "Transaction reference must not exceed 100 characters.");
                return;
            }

            try (Connection con = DBConnection.getConnection()) {
                con.setAutoCommit(false);

                try {
                    BigDecimal totalAmount;
                    BigDecimal currentPaid;
                    String currentStatus;

                    String lockSql =
                            "SELECT total_amount, paid_amount, status " +
                            "FROM invoices WHERE invoice_id = ? FOR UPDATE";

                    try (PreparedStatement ps = con.prepareStatement(lockSql)) {
                        ps.setInt(1, invoiceId);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (!rs.next()) {
                                con.rollback();
                                sendJsonMessage(response, 404, false, "Invoice not found.");
                                return;
                            }
                            totalAmount = rs.getBigDecimal("total_amount");
                            currentPaid = rs.getBigDecimal("paid_amount");
                            currentStatus = rs.getString("status");
                        }
                    }

                    if ("Cancelled".equals(currentStatus)) {
                        con.rollback();
                        sendJsonMessage(response, 400, false,
                                "Cannot record a payment against a cancelled invoice.");
                        return;
                    }

                    BigDecimal outstanding = totalAmount.subtract(currentPaid);
                    if (outstanding.compareTo(BigDecimal.ZERO) <= 0) {
                        con.rollback();
                        sendJsonMessage(response, 400, false,
                                "This invoice is already fully paid.");
                        return;
                    }

                    if (amount.compareTo(outstanding) > 0) {
                        con.rollback();
                        sendJsonMessage(response, 400, false,
                                "Payment amount exceeds the outstanding balance of ₹ "
                                        + outstanding.toPlainString() + ".");
                        return;
                    }

                    // Prevent duplicate payment with identical transaction reference on the same invoice
                    if (!reference.isBlank()) {
                        String dupSql =
                                "SELECT 1 FROM payments WHERE invoice_id = ? AND transaction_reference = ?";
                        try (PreparedStatement ps = con.prepareStatement(dupSql)) {
                            ps.setInt(1, invoiceId);
                            ps.setString(2, reference);
                            try (ResultSet rs = ps.executeQuery()) {
                                if (rs.next()) {
                                    con.rollback();
                                    sendJsonMessage(response, 409, false,
                                            "A payment with this transaction reference has already been recorded for this invoice.");
                                    return;
                                }
                            }
                        }
                    }

                    int paymentId;
                    String insertSql =
                            "INSERT INTO payments " +
                            "(invoice_id, recorded_by, payment_date, amount, payment_method, transaction_reference, notes) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?)";

                    try (PreparedStatement ps = con.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
                        ps.setInt(1, invoiceId);
                        ps.setInt(2, userId);
                        ps.setDate(3, Date.valueOf(paymentDate));
                        ps.setBigDecimal(4, amount);
                        ps.setString(5, paymentMethod);
                        ps.setString(6, reference.isBlank() ? null : reference);
                        ps.setString(7, notes.isBlank() ? null : notes);
                        ps.executeUpdate();

                        try (ResultSet keys = ps.getGeneratedKeys()) {
                            if (!keys.next()) {
                                throw new SQLException("Could not generate payment ID.");
                            }
                            paymentId = keys.getInt(1);
                        }
                    }

                    BigDecimal newPaidAmount = currentPaid.add(amount);
                    BigDecimal remainingBalance = totalAmount.subtract(newPaidAmount).max(BigDecimal.ZERO);
                    String newStatus = remainingBalance.compareTo(BigDecimal.ZERO) == 0
                            ? "Paid"
                            : "Partially Paid";

                    String updateInvoiceSql =
                            "UPDATE invoices SET paid_amount = ?, status = ? WHERE invoice_id = ?";
                    try (PreparedStatement ps = con.prepareStatement(updateInvoiceSql)) {
                        ps.setBigDecimal(1, newPaidAmount);
                        ps.setString(2, newStatus);
                        ps.setInt(3, invoiceId);
                        ps.executeUpdate();
                    }

                    con.commit();

                    Map<String, Object> result = new LinkedHashMap<>();
                    result.put("success", true);
                    result.put("message", "Payment recorded successfully.");
                    result.put("paymentId", paymentId);
                    result.put("invoiceId", invoiceId);
                    result.put("paidAmount", newPaidAmount);
                    result.put("remainingBalance", remainingBalance);
                    result.put("invoiceStatus", newStatus);

                    response.setStatus(201);
                    response.getWriter().write(gson.toJson(result));

                } catch (Exception e) {
                    con.rollback();
                    throw e;
                } finally {
                    con.setAutoCommit(true);
                }
            }

        } catch (JsonParseException | IllegalStateException e) {
            sendJsonMessage(response, 400, false, "Invalid JSON request payload.");
        } catch (Exception e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not record payment.");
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

        int paymentId = parsePositiveInt(request.getParameter("id"));
        if (paymentId <= 0) {
            sendJsonMessage(response, 400, false, "Valid payment ID is required.");
            return;
        }

        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);

            try {
                int invoiceId;
                BigDecimal paymentAmount;

                String findPaymentSql =
                        "SELECT invoice_id, amount FROM payments WHERE payment_id = ? FOR UPDATE";
                try (PreparedStatement ps = con.prepareStatement(findPaymentSql)) {
                    ps.setInt(1, paymentId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            con.rollback();
                            sendJsonMessage(response, 404, false, "Payment not found.");
                            return;
                        }
                        invoiceId = rs.getInt("invoice_id");
                        paymentAmount = rs.getBigDecimal("amount");
                    }
                }

                BigDecimal totalAmount;
                BigDecimal currentPaid;
                Date dueDate;
                String currentStatus;

                String lockInvSql =
                        "SELECT total_amount, paid_amount, due_date, status " +
                        "FROM invoices WHERE invoice_id = ? FOR UPDATE";
                try (PreparedStatement ps = con.prepareStatement(lockInvSql)) {
                    ps.setInt(1, invoiceId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            con.rollback();
                            sendJsonMessage(response, 404, false, "Linked invoice not found.");
                            return;
                        }
                        totalAmount = rs.getBigDecimal("total_amount");
                        currentPaid = rs.getBigDecimal("paid_amount");
                        dueDate = rs.getDate("due_date");
                        currentStatus = rs.getString("status");
                    }
                }

                try (PreparedStatement delPs = con.prepareStatement(
                        "DELETE FROM payments WHERE payment_id = ?")) {
                    delPs.setInt(1, paymentId);
                    delPs.executeUpdate();
                }

                BigDecimal newPaid = currentPaid.subtract(paymentAmount).max(BigDecimal.ZERO);
                String newStatus;
                if ("Cancelled".equals(currentStatus)) {
                    newStatus = "Cancelled";
                } else if (newPaid.compareTo(totalAmount) >= 0) {
                    newStatus = "Paid";
                } else if (newPaid.compareTo(BigDecimal.ZERO) > 0) {
                    newStatus = "Partially Paid";
                } else if (dueDate != null && dueDate.toLocalDate().isBefore(LocalDate.now())) {
                    newStatus = "Overdue";
                } else {
                    newStatus = "Issued";
                }

                try (PreparedStatement updPs = con.prepareStatement(
                        "UPDATE invoices SET paid_amount = ?, status = ? WHERE invoice_id = ?")) {
                    updPs.setBigDecimal(1, newPaid);
                    updPs.setString(2, newStatus);
                    updPs.setInt(3, invoiceId);
                    updPs.executeUpdate();
                }

                con.commit();

                Map<String, Object> result = new LinkedHashMap<>();
                result.put("success", true);
                result.put("message", "Payment reversed and invoice balance updated.");
                result.put("invoiceId", invoiceId);
                result.put("paidAmount", newPaid);
                result.put("invoiceStatus", newStatus);

                response.setStatus(200);
                response.getWriter().write(gson.toJson(result));

            } catch (Exception e) {
                con.rollback();
                throw e;
            } finally {
                con.setAutoCommit(true);
            }
        } catch (Exception e) {
            e.printStackTrace();
            sendJsonMessage(response, 500, false, "Could not reverse payment.");
        }
    }
}
