package com.buildsync.controller;

import com.buildsync.database.DBConnection;
import com.google.gson.Gson;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@WebServlet("/reports-data")
public class ReportServlet extends HttpServlet {

    private static final Set<String> VALID_TYPES = Set.of(
            "project-summary",
            "project-status",
            "client-projects",
            "invoices",
            "payments",
            "outstanding"
    );

    private static final List<String> ALL_PROJECT_STATUSES = List.of(
            "Created", "Planning", "In Progress", "On Hold", "Completed", "Cancelled"
    );

    private final Gson gson = new Gson();

    private boolean isLoggedIn(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session != null && session.getAttribute("userId") != null;
    }

    private void sendError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        Map<String, Object> err = new LinkedHashMap<>();
        err.put("success", false);
        err.put("message", message);
        response.getWriter().write(gson.toJson(err));
    }

    private LocalDate parseOptionalDate(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        return LocalDate.parse(raw.trim());
    }

    private String safeText(String value) {
        return value == null ? "" : value;
    }

    @Override
    protected void doGet(HttpServletRequest request,
                         HttpServletResponse response)
            throws ServletException, IOException {

        if (!isLoggedIn(request)) {
            sendError(response, 401, "Please log in first.");
            return;
        }

        String type = request.getParameter("type");
        if (type == null || type.trim().isEmpty()) {
            type = "project-summary";
        } else {
            type = type.trim().toLowerCase();
        }

        if (!VALID_TYPES.contains(type)) {
            sendError(response, 400, "Invalid report type.");
            return;
        }

        LocalDate fromDate;
        LocalDate toDate;
        try {
            fromDate = parseOptionalDate(request.getParameter("fromDate"));
            toDate = parseOptionalDate(request.getParameter("toDate"));
        } catch (DateTimeParseException e) {
            sendError(response, 400, "Invalid date filter format. Use YYYY-MM-DD.");
            return;
        }

        if (fromDate != null && toDate != null && toDate.isBefore(fromDate)) {
            sendError(response, 400, "End date cannot be earlier than start date.");
            return;
        }

        String statusFilter = safeText(request.getParameter("status")).trim();
        String search = safeText(request.getParameter("search")).trim();
        String format = safeText(request.getParameter("format")).trim().toLowerCase();

        try (Connection con = DBConnection.getConnection()) {
            ReportResult report = switch (type) {
                case "project-summary" -> buildProjectSummaryReport(con, fromDate, toDate, statusFilter, search);
                case "project-status" -> buildProjectStatusReport(con, fromDate, toDate);
                case "client-projects" -> buildClientProjectsReport(con, search);
                case "invoices" -> buildInvoiceReport(con, fromDate, toDate, statusFilter, search);
                case "payments" -> buildPaymentReport(con, fromDate, toDate, statusFilter, search);
                case "outstanding" -> buildOutstandingReport(con, fromDate, toDate, search);
                default -> throw new IllegalArgumentException("Unsupported report type.");
            };

            if ("csv".equals(format)) {
                writeCsvResponse(response, type, report);
                return;
            }

            response.setStatus(HttpServletResponse.SC_OK);
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("type", type);
            payload.put("title", report.title);
            payload.put("columns", report.columns);
            payload.put("summary", report.summary);
            payload.put("rows", report.rows);
            response.getWriter().write(gson.toJson(payload));

        } catch (SQLException e) {
            e.printStackTrace();
            sendError(response, 500, "Could not generate report.");
        }
    }

    private ReportResult buildProjectSummaryReport(Connection con,
                                                   LocalDate fromDate,
                                                   LocalDate toDate,
                                                   String statusFilter,
                                                   String search) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT p.project_id, p.project_name, c.client_name, " +
                "COALESCE(u.full_name, 'Unassigned') AS manager_name, " +
                "p.status, p.start_date, p.expected_end_date, p.budget, " +
                "(SELECT COALESCE(SUM(e.total_cost), 0) FROM estimates e WHERE e.project_id = p.project_id) AS estimated_cost, " +
                "(SELECT COALESCE(SUM(i.total_amount), 0) FROM invoices i WHERE i.project_id = p.project_id AND i.status <> 'Cancelled') AS total_invoiced, " +
                "(SELECT COALESCE(SUM(i.paid_amount), 0) FROM invoices i WHERE i.project_id = p.project_id AND i.status <> 'Cancelled') AS total_paid " +
                "FROM projects p " +
                "INNER JOIN clients c ON p.client_id = c.client_id " +
                "LEFT JOIN users u ON p.manager_id = u.user_id " +
                "WHERE 1 = 1 "
        );

        List<Object> params = new ArrayList<>();
        if (fromDate != null) {
            sql.append("AND p.start_date >= ? ");
            params.add(Date.valueOf(fromDate));
        }
        if (toDate != null) {
            sql.append("AND p.start_date <= ? ");
            params.add(Date.valueOf(toDate));
        }
        if (!statusFilter.isEmpty()) {
            sql.append("AND p.status = ? ");
            params.add(statusFilter);
        }
        if (!search.isEmpty()) {
            sql.append("AND (LOWER(p.project_name) LIKE ? OR LOWER(c.client_name) LIKE ? OR LOWER(COALESCE(u.full_name, '')) LIKE ?) ");
            String like = "%" + search.toLowerCase() + "%";
            params.add(like);
            params.add(like);
            params.add(like);
        }
        sql.append("ORDER BY p.project_id DESC");

        ReportResult report = new ReportResult(
                "Project Summary Report",
                List.of("Project ID", "Project Name", "Client", "Manager", "Status",
                        "Start Date", "Expected End", "Budget", "Estimated Cost",
                        "Total Invoiced", "Total Paid", "Outstanding")
        );

        BigDecimal totalBudget = BigDecimal.ZERO;
        BigDecimal totalInvoiced = BigDecimal.ZERO;
        BigDecimal totalPaid = BigDecimal.ZERO;
        BigDecimal totalOutstanding = BigDecimal.ZERO;

        try (PreparedStatement ps = con.prepareStatement(sql.toString())) {
            bindParams(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    BigDecimal budget = rs.getBigDecimal("budget");
                    BigDecimal estimated = rs.getBigDecimal("estimated_cost");
                    BigDecimal invoiced = rs.getBigDecimal("total_invoiced");
                    BigDecimal paid = rs.getBigDecimal("total_paid");
                    BigDecimal outstanding = invoiced.subtract(paid).max(BigDecimal.ZERO);

                    totalBudget = totalBudget.add(budget);
                    totalInvoiced = totalInvoiced.add(invoiced);
                    totalPaid = totalPaid.add(paid);
                    totalOutstanding = totalOutstanding.add(outstanding);

                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("Project ID", rs.getInt("project_id"));
                    row.put("Project Name", rs.getString("project_name"));
                    row.put("Client", rs.getString("client_name"));
                    row.put("Manager", rs.getString("manager_name"));
                    row.put("Status", rs.getString("status"));
                    Date sd = rs.getDate("start_date");
                    row.put("Start Date", sd == null ? "" : sd.toString());
                    Date ed = rs.getDate("expected_end_date");
                    row.put("Expected End", ed == null ? "" : ed.toString());
                    row.put("Budget", budget);
                    row.put("Estimated Cost", estimated);
                    row.put("Total Invoiced", invoiced);
                    row.put("Total Paid", paid);
                    row.put("Outstanding", outstanding);
                    report.rows.add(row);
                }
            }
        }

        report.summary.put("Total Projects", report.rows.size());
        report.summary.put("Total Budget", totalBudget);
        report.summary.put("Total Invoiced", totalInvoiced);
        report.summary.put("Total Paid", totalPaid);
        report.summary.put("Total Outstanding", totalOutstanding);
        return report;
    }

    private ReportResult buildProjectStatusReport(Connection con,
                                                  LocalDate fromDate,
                                                  LocalDate toDate) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT status, COUNT(*) AS project_count, COALESCE(SUM(budget), 0) AS total_budget " +
                "FROM projects WHERE 1 = 1 "
        );
        List<Object> params = new ArrayList<>();
        if (fromDate != null) {
            sql.append("AND start_date >= ? ");
            params.add(Date.valueOf(fromDate));
        }
        if (toDate != null) {
            sql.append("AND start_date <= ? ");
            params.add(Date.valueOf(toDate));
        }
        sql.append("GROUP BY status");

        Map<String, Integer> counts = new LinkedHashMap<>();
        Map<String, BigDecimal> budgets = new LinkedHashMap<>();
        for (String s : ALL_PROJECT_STATUSES) {
            counts.put(s, 0);
            budgets.put(s, BigDecimal.ZERO);
        }

        int grandCount = 0;
        BigDecimal grandBudget = BigDecimal.ZERO;

        try (PreparedStatement ps = con.prepareStatement(sql.toString())) {
            bindParams(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String status = rs.getString("status");
                    int cnt = rs.getInt("project_count");
                    BigDecimal b = rs.getBigDecimal("total_budget");
                    counts.put(status, cnt);
                    budgets.put(status, b);
                    grandCount += cnt;
                    grandBudget = grandBudget.add(b);
                }
            }
        }

        ReportResult report = new ReportResult(
                "Project Status Report",
                List.of("Status", "Project Count", "Share (%)", "Total Budget", "Average Budget")
        );

        for (String status : ALL_PROJECT_STATUSES) {
            int cnt = counts.get(status);
            BigDecimal b = budgets.get(status);
            BigDecimal share = grandCount == 0
                    ? BigDecimal.ZERO
                    : BigDecimal.valueOf(cnt * 100.0 / grandCount).setScale(1, RoundingMode.HALF_UP);
            BigDecimal avg = cnt == 0
                    ? BigDecimal.ZERO
                    : b.divide(BigDecimal.valueOf(cnt), 2, RoundingMode.HALF_UP);

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("Status", status);
            row.put("Project Count", cnt);
            row.put("Share (%)", share);
            row.put("Total Budget", b);
            row.put("Average Budget", avg);
            report.rows.add(row);
        }

        report.summary.put("Total Projects", grandCount);
        report.summary.put("Total Budget", grandBudget);
        return report;
    }

    private ReportResult buildClientProjectsReport(Connection con, String search) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT c.client_id, c.client_name, c.email, c.phone, " +
                "(SELECT COUNT(*) FROM projects p WHERE p.client_id = c.client_id) AS total_projects, " +
                "(SELECT COUNT(*) FROM projects p WHERE p.client_id = c.client_id AND p.status NOT IN ('Completed', 'Cancelled')) AS active_projects, " +
                "(SELECT COUNT(*) FROM projects p WHERE p.client_id = c.client_id AND p.status = 'Completed') AS completed_projects, " +
                "(SELECT COALESCE(SUM(p.budget), 0) FROM projects p WHERE p.client_id = c.client_id) AS total_budget, " +
                "(SELECT COALESCE(SUM(i.total_amount), 0) FROM invoices i INNER JOIN projects p ON i.project_id = p.project_id WHERE p.client_id = c.client_id AND i.status <> 'Cancelled') AS total_invoiced, " +
                "(SELECT COALESCE(SUM(i.paid_amount), 0) FROM invoices i INNER JOIN projects p ON i.project_id = p.project_id WHERE p.client_id = c.client_id AND i.status <> 'Cancelled') AS total_paid " +
                "FROM clients c WHERE 1 = 1 "
        );

        List<Object> params = new ArrayList<>();
        if (!search.isEmpty()) {
            sql.append("AND (LOWER(c.client_name) LIKE ? OR LOWER(COALESCE(c.email, '')) LIKE ? OR LOWER(COALESCE(c.phone, '')) LIKE ?) ");
            String like = "%" + search.toLowerCase() + "%";
            params.add(like);
            params.add(like);
            params.add(like);
        }
        sql.append("ORDER BY c.client_name ASC");

        ReportResult report = new ReportResult(
                "Client-Wise Project Report",
                List.of("Client ID", "Client Name", "Email", "Phone", "Total Projects",
                        "Active Projects", "Completed Projects", "Total Budget",
                        "Total Invoiced", "Total Paid", "Outstanding")
        );

        int totalProjects = 0;
        BigDecimal totalBudget = BigDecimal.ZERO;
        BigDecimal totalInvoiced = BigDecimal.ZERO;
        BigDecimal totalOutstanding = BigDecimal.ZERO;

        try (PreparedStatement ps = con.prepareStatement(sql.toString())) {
            bindParams(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int projCnt = rs.getInt("total_projects");
                    BigDecimal budget = rs.getBigDecimal("total_budget");
                    BigDecimal invoiced = rs.getBigDecimal("total_invoiced");
                    BigDecimal paid = rs.getBigDecimal("total_paid");
                    BigDecimal outstanding = invoiced.subtract(paid).max(BigDecimal.ZERO);

                    totalProjects += projCnt;
                    totalBudget = totalBudget.add(budget);
                    totalInvoiced = totalInvoiced.add(invoiced);
                    totalOutstanding = totalOutstanding.add(outstanding);

                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("Client ID", rs.getInt("client_id"));
                    row.put("Client Name", rs.getString("client_name"));
                    row.put("Email", safeText(rs.getString("email")));
                    row.put("Phone", safeText(rs.getString("phone")));
                    row.put("Total Projects", projCnt);
                    row.put("Active Projects", rs.getInt("active_projects"));
                    row.put("Completed Projects", rs.getInt("completed_projects"));
                    row.put("Total Budget", budget);
                    row.put("Total Invoiced", invoiced);
                    row.put("Total Paid", paid);
                    row.put("Outstanding", outstanding);
                    report.rows.add(row);
                }
            }
        }

        report.summary.put("Total Clients", report.rows.size());
        report.summary.put("Total Projects", totalProjects);
        report.summary.put("Total Budget", totalBudget);
        report.summary.put("Total Invoiced", totalInvoiced);
        report.summary.put("Total Outstanding", totalOutstanding);
        return report;
    }

    private ReportResult buildInvoiceReport(Connection con,
                                            LocalDate fromDate,
                                            LocalDate toDate,
                                            String statusFilter,
                                            String search) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT i.invoice_number, p.project_name, c.client_name, " +
                "i.invoice_date, i.due_date, i.total_amount, i.paid_amount, i.status " +
                "FROM invoices i " +
                "INNER JOIN projects p ON i.project_id = p.project_id " +
                "INNER JOIN clients c ON p.client_id = c.client_id " +
                "WHERE 1 = 1 "
        );

        List<Object> params = new ArrayList<>();
        if (fromDate != null) {
            sql.append("AND i.invoice_date >= ? ");
            params.add(Date.valueOf(fromDate));
        }
        if (toDate != null) {
            sql.append("AND i.invoice_date <= ? ");
            params.add(Date.valueOf(toDate));
        }
        if (!statusFilter.isEmpty()) {
            sql.append("AND i.status = ? ");
            params.add(statusFilter);
        }
        if (!search.isEmpty()) {
            sql.append("AND (LOWER(i.invoice_number) LIKE ? OR LOWER(p.project_name) LIKE ? OR LOWER(c.client_name) LIKE ?) ");
            String like = "%" + search.toLowerCase() + "%";
            params.add(like);
            params.add(like);
            params.add(like);
        }
        sql.append("ORDER BY i.invoice_date DESC, i.invoice_id DESC");

        ReportResult report = new ReportResult(
                "Invoice Report",
                List.of("Invoice No.", "Project", "Client", "Invoice Date", "Due Date",
                        "Total Amount", "Paid Amount", "Outstanding", "Status")
        );

        BigDecimal totalBilled = BigDecimal.ZERO;
        BigDecimal totalPaid = BigDecimal.ZERO;
        BigDecimal totalOutstanding = BigDecimal.ZERO;

        try (PreparedStatement ps = con.prepareStatement(sql.toString())) {
            bindParams(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    BigDecimal total = rs.getBigDecimal("total_amount");
                    BigDecimal paid = rs.getBigDecimal("paid_amount");
                    String status = rs.getString("status");
                    BigDecimal outstanding = "Cancelled".equals(status)
                            ? BigDecimal.ZERO
                            : total.subtract(paid).max(BigDecimal.ZERO);

                    if (!"Cancelled".equals(status)) {
                        totalBilled = totalBilled.add(total);
                        totalPaid = totalPaid.add(paid);
                        totalOutstanding = totalOutstanding.add(outstanding);
                    }

                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("Invoice No.", rs.getString("invoice_number"));
                    row.put("Project", rs.getString("project_name"));
                    row.put("Client", rs.getString("client_name"));
                    Date invDate = rs.getDate("invoice_date");
                    row.put("Invoice Date", invDate == null ? "" : invDate.toString());
                    Date dueDate = rs.getDate("due_date");
                    row.put("Due Date", dueDate == null ? "" : dueDate.toString());
                    row.put("Total Amount", total);
                    row.put("Paid Amount", paid);
                    row.put("Outstanding", outstanding);
                    row.put("Status", status);
                    report.rows.add(row);
                }
            }
        }

        report.summary.put("Total Invoices", report.rows.size());
        report.summary.put("Total Invoiced (Active)", totalBilled);
        report.summary.put("Total Paid", totalPaid);
        report.summary.put("Total Outstanding", totalOutstanding);
        return report;
    }

    private ReportResult buildPaymentReport(Connection con,
                                            LocalDate fromDate,
                                            LocalDate toDate,
                                            String methodFilter,
                                            String search) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT pay.payment_id, pay.payment_date, i.invoice_number, p.project_name, c.client_name, " +
                "pay.payment_method, pay.transaction_reference, pay.amount, " +
                "COALESCE(u.full_name, 'System') AS recorded_by_name " +
                "FROM payments pay " +
                "INNER JOIN invoices i ON pay.invoice_id = i.invoice_id " +
                "INNER JOIN projects p ON i.project_id = p.project_id " +
                "INNER JOIN clients c ON p.client_id = c.client_id " +
                "LEFT JOIN users u ON pay.recorded_by = u.user_id " +
                "WHERE 1 = 1 "
        );

        List<Object> params = new ArrayList<>();
        if (fromDate != null) {
            sql.append("AND pay.payment_date >= ? ");
            params.add(Date.valueOf(fromDate));
        }
        if (toDate != null) {
            sql.append("AND pay.payment_date <= ? ");
            params.add(Date.valueOf(toDate));
        }
        if (!methodFilter.isEmpty()) {
            sql.append("AND pay.payment_method = ? ");
            params.add(methodFilter);
        }
        if (!search.isEmpty()) {
            sql.append("AND (LOWER(i.invoice_number) LIKE ? OR LOWER(p.project_name) LIKE ? OR LOWER(c.client_name) LIKE ? OR LOWER(COALESCE(pay.transaction_reference, '')) LIKE ?) ");
            String like = "%" + search.toLowerCase() + "%";
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }
        sql.append("ORDER BY pay.payment_date DESC, pay.payment_id DESC");

        ReportResult report = new ReportResult(
                "Payment Report",
                List.of("Payment ID", "Payment Date", "Invoice No.", "Project", "Client",
                        "Payment Method", "Reference", "Amount", "Recorded By")
        );

        BigDecimal totalAmount = BigDecimal.ZERO;

        try (PreparedStatement ps = con.prepareStatement(sql.toString())) {
            bindParams(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    BigDecimal amt = rs.getBigDecimal("amount");
                    totalAmount = totalAmount.add(amt);

                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("Payment ID", rs.getInt("payment_id"));
                    Date payDate = rs.getDate("payment_date");
                    row.put("Payment Date", payDate == null ? "" : payDate.toString());
                    row.put("Invoice No.", rs.getString("invoice_number"));
                    row.put("Project", rs.getString("project_name"));
                    row.put("Client", rs.getString("client_name"));
                    row.put("Payment Method", rs.getString("payment_method"));
                    row.put("Reference", safeText(rs.getString("transaction_reference")));
                    row.put("Amount", amt);
                    row.put("Recorded By", rs.getString("recorded_by_name"));
                    report.rows.add(row);
                }
            }
        }

        report.summary.put("Total Payments", report.rows.size());
        report.summary.put("Total Amount Received", totalAmount);
        return report;
    }

    private ReportResult buildOutstandingReport(Connection con,
                                                LocalDate fromDate,
                                                LocalDate toDate,
                                                String search) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT i.invoice_number, p.project_name, c.client_name, " +
                "i.invoice_date, i.due_date, i.total_amount, i.paid_amount, i.status, " +
                "CASE WHEN i.due_date IS NOT NULL AND i.due_date < CURDATE() " +
                "     THEN DATEDIFF(CURDATE(), i.due_date) ELSE 0 END AS days_overdue " +
                "FROM invoices i " +
                "INNER JOIN projects p ON i.project_id = p.project_id " +
                "INNER JOIN clients c ON p.client_id = c.client_id " +
                "WHERE i.status NOT IN ('Paid', 'Cancelled') " +
                "AND (i.total_amount - i.paid_amount) > 0 "
        );

        List<Object> params = new ArrayList<>();
        if (fromDate != null) {
            sql.append("AND i.invoice_date >= ? ");
            params.add(Date.valueOf(fromDate));
        }
        if (toDate != null) {
            sql.append("AND i.invoice_date <= ? ");
            params.add(Date.valueOf(toDate));
        }
        if (!search.isEmpty()) {
            sql.append("AND (LOWER(i.invoice_number) LIKE ? OR LOWER(p.project_name) LIKE ? OR LOWER(c.client_name) LIKE ?) ");
            String like = "%" + search.toLowerCase() + "%";
            params.add(like);
            params.add(like);
            params.add(like);
        }
        sql.append("ORDER BY days_overdue DESC, i.due_date ASC, i.invoice_id DESC");

        ReportResult report = new ReportResult(
                "Outstanding Payments Report",
                List.of("Invoice No.", "Project", "Client", "Invoice Date", "Due Date",
                        "Days Overdue", "Total Amount", "Paid Amount", "Outstanding", "Status")
        );

        BigDecimal totalOutstanding = BigDecimal.ZERO;
        BigDecimal totalOverdue = BigDecimal.ZERO;

        try (PreparedStatement ps = con.prepareStatement(sql.toString())) {
            bindParams(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    BigDecimal total = rs.getBigDecimal("total_amount");
                    BigDecimal paid = rs.getBigDecimal("paid_amount");
                    BigDecimal outstanding = total.subtract(paid).max(BigDecimal.ZERO);
                    int daysOverdue = rs.getInt("days_overdue");

                    totalOutstanding = totalOutstanding.add(outstanding);
                    if (daysOverdue > 0 || "Overdue".equals(rs.getString("status"))) {
                        totalOverdue = totalOverdue.add(outstanding);
                    }

                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("Invoice No.", rs.getString("invoice_number"));
                    row.put("Project", rs.getString("project_name"));
                    row.put("Client", rs.getString("client_name"));
                    Date invDate = rs.getDate("invoice_date");
                    row.put("Invoice Date", invDate == null ? "" : invDate.toString());
                    Date dueDate = rs.getDate("due_date");
                    row.put("Due Date", dueDate == null ? "" : dueDate.toString());
                    row.put("Days Overdue", daysOverdue);
                    row.put("Total Amount", total);
                    row.put("Paid Amount", paid);
                    row.put("Outstanding", outstanding);
                    row.put("Status", rs.getString("status"));
                    report.rows.add(row);
                }
            }
        }

        report.summary.put("Outstanding Invoices", report.rows.size());
        report.summary.put("Total Outstanding", totalOutstanding);
        report.summary.put("Total Overdue", totalOverdue);
        return report;
    }

    private void bindParams(PreparedStatement ps, List<Object> params) throws SQLException {
        for (int i = 0; i < params.size(); i++) {
            Object value = params.get(i);
            if (value instanceof Date d) {
                ps.setDate(i + 1, d);
            } else {
                ps.setString(i + 1, String.valueOf(value));
            }
        }
    }

    private void writeCsvResponse(HttpServletResponse response,
                                  String type,
                                  ReportResult report) throws IOException {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("text/csv; charset=UTF-8");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Content-Disposition",
                "attachment; filename=\"buildsync-" + type + "-report.csv\"");

        StringBuilder csv = new StringBuilder();
        for (int i = 0; i < report.columns.size(); i++) {
            if (i > 0) csv.append(',');
            csv.append(escapeCsv(report.columns.get(i)));
        }
        csv.append('\n');

        for (Map<String, Object> row : report.rows) {
            for (int i = 0; i < report.columns.size(); i++) {
                if (i > 0) csv.append(',');
                Object val = row.get(report.columns.get(i));
                csv.append(escapeCsv(val == null ? "" : String.valueOf(val)));
            }
            csv.append('\n');
        }

        response.getWriter().write(csv.toString());
    }

    private String escapeCsv(String value) {
        String s = value == null ? "" : value;
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    private static final class ReportResult {
        final String title;
        final List<String> columns;
        final Map<String, Object> summary = new LinkedHashMap<>();
        final List<Map<String, Object>> rows = new ArrayList<>();

        ReportResult(String title, List<String> columns) {
            this.title = title;
            this.columns = columns;
        }
    }
}
