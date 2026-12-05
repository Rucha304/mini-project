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
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@WebServlet("/dashboard-data")
public class DashboardServlet extends HttpServlet {

    private static final List<String> ALL_PROJECT_STATUSES = List.of(
            "Created", "Planning", "In Progress", "On Hold", "Completed", "Cancelled"
    );

    private static final DateTimeFormatter MONTH_LABEL_FMT =
            DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);

    private final Gson gson = new Gson();

    private boolean isLoggedIn(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session != null && session.getAttribute("userId") != null;
    }

    private int progressForStatus(String status) {
        if (status == null) {
            return 0;
        }
        return switch (status) {
            case "Created" -> 5;
            case "Planning" -> 20;
            case "In Progress" -> 55;
            case "On Hold" -> 40;
            case "Completed" -> 100;
            case "Cancelled" -> 0;
            default -> 0;
        };
    }

    @Override
    protected void doGet(HttpServletRequest request,
                         HttpServletResponse response)
            throws ServletException, IOException {

        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        if (!isLoggedIn(request)) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.getWriter().write("{\"error\":\"Unauthorized\",\"message\":\"Please log in first.\"}");
            return;
        }

        HttpSession session = request.getSession(false);
        String period = request.getParameter("period");
        if (!"month".equalsIgnoreCase(period)) {
            period = "year";
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("fullName", session.getAttribute("fullName") == null
                ? "BuildSync User" : String.valueOf(session.getAttribute("fullName")));
        result.put("role", session.getAttribute("role") == null
                ? "" : String.valueOf(session.getAttribute("role")));
        result.put("period", period);

        try (Connection con = DBConnection.getConnection()) {
            populateProjectStats(con, result);
            populateClientAndEstimateStats(con, result);
            populateInvoiceAndPaymentStats(con, result);
            populateFinancialChartSeries(con, period, result);
            populateRecentProjectsAndDeadlines(con, result);
            populateRecentInvoices(con, result);

            response.setStatus(HttpServletResponse.SC_OK);
            response.getWriter().write(gson.toJson(result));

        } catch (SQLException e) {
            e.printStackTrace();
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            response.getWriter().write("{\"error\":\"Server Error\",\"message\":\"Could not load dashboard data.\"}");
        }
    }

    private void populateProjectStats(Connection con, Map<String, Object> result)
            throws SQLException {

        String summarySql =
                "SELECT " +
                "COUNT(*) AS total_projects, " +
                "COALESCE(SUM(CASE WHEN status NOT IN ('Completed', 'Cancelled') THEN 1 ELSE 0 END), 0) AS active_projects, " +
                "COALESCE(SUM(CASE WHEN status = 'Completed' THEN 1 ELSE 0 END), 0) AS completed_projects, " +
                "COALESCE(SUM(budget), 0) AS total_budget " +
                "FROM projects";

        try (PreparedStatement ps = con.prepareStatement(summarySql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                result.put("totalProjects", rs.getInt("total_projects"));
                result.put("activeProjects", rs.getInt("active_projects"));
                result.put("completedProjects", rs.getInt("completed_projects"));
                result.put("totalProjectValue", rs.getBigDecimal("total_budget"));
            }
        }

        Map<String, Integer> statusDistribution = new LinkedHashMap<>();
        for (String status : ALL_PROJECT_STATUSES) {
            statusDistribution.put(status, 0);
        }

        String distSql = "SELECT status, COUNT(*) AS cnt FROM projects GROUP BY status";
        try (PreparedStatement ps = con.prepareStatement(distSql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String st = rs.getString("status");
                if (st != null) {
                    statusDistribution.put(st, rs.getInt("cnt"));
                }
            }
        }
        result.put("projectStatusDistribution", statusDistribution);
    }

    private void populateClientAndEstimateStats(Connection con, Map<String, Object> result)
            throws SQLException {

        try (PreparedStatement ps = con.prepareStatement("SELECT COUNT(*) FROM clients");
             ResultSet rs = ps.executeQuery()) {
            result.put("totalClients", rs.next() ? rs.getInt(1) : 0);
        }

        String estimateSql =
                "SELECT COUNT(*) AS total_estimates, COALESCE(SUM(total_cost), 0) AS total_estimated " +
                "FROM estimates";
        try (PreparedStatement ps = con.prepareStatement(estimateSql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                result.put("totalEstimates", rs.getInt("total_estimates"));
                result.put("totalEstimatedCost", rs.getBigDecimal("total_estimated"));
            }
        }
    }

    private void populateInvoiceAndPaymentStats(Connection con, Map<String, Object> result)
            throws SQLException {

        String invoiceSql =
                "SELECT " +
                "COUNT(*) AS total_invoices, " +
                "COALESCE(SUM(CASE WHEN status NOT IN ('Paid', 'Cancelled') THEN 1 ELSE 0 END), 0) AS pending_invoices, " +
                "COALESCE(SUM(CASE WHEN status <> 'Cancelled' THEN total_amount ELSE 0 END), 0) AS total_billed, " +
                "COALESCE(SUM(CASE WHEN status <> 'Cancelled' THEN paid_amount ELSE 0 END), 0) AS invoice_paid, " +
                "COALESCE(SUM(CASE WHEN status NOT IN ('Paid', 'Cancelled') " +
                "    THEN GREATEST(total_amount - paid_amount, 0) ELSE 0 END), 0) AS outstanding_amount, " +
                "COALESCE(SUM(CASE WHEN (status = 'Overdue' OR (status NOT IN ('Paid', 'Cancelled') " +
                "    AND due_date IS NOT NULL AND due_date < CURDATE())) " +
                "    THEN GREATEST(total_amount - paid_amount, 0) ELSE 0 END), 0) AS overdue_amount " +
                "FROM invoices";

        BigDecimal totalBilled = BigDecimal.ZERO;
        BigDecimal outstandingAmount = BigDecimal.ZERO;
        BigDecimal overdueAmount = BigDecimal.ZERO;

        try (PreparedStatement ps = con.prepareStatement(invoiceSql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                result.put("totalInvoices", rs.getInt("total_invoices"));
                result.put("pendingInvoices", rs.getInt("pending_invoices"));
                totalBilled = rs.getBigDecimal("total_billed");
                outstandingAmount = rs.getBigDecimal("outstanding_amount");
                overdueAmount = rs.getBigDecimal("overdue_amount");
            }
        }

        BigDecimal totalPaymentsReceived = BigDecimal.ZERO;
        int totalPaymentsCount = 0;

        String paymentSql =
                "SELECT COUNT(*) AS payment_count, COALESCE(SUM(amount), 0) AS total_payments " +
                "FROM payments";
        try (PreparedStatement ps = con.prepareStatement(paymentSql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                totalPaymentsCount = rs.getInt("payment_count");
                totalPaymentsReceived = rs.getBigDecimal("total_payments");
            }
        }

        result.put("totalBilled", totalBilled);
        result.put("totalPaymentsCount", totalPaymentsCount);
        result.put("totalReceived", totalPaymentsReceived);
        result.put("totalPaymentsReceived", totalPaymentsReceived);
        result.put("outstandingAmount", outstandingAmount);
        result.put("pendingPayments", outstandingAmount);
        result.put("overdueAmount", overdueAmount);
    }

    private void populateFinancialChartSeries(Connection con,
                                              String period,
                                              Map<String, Object> result)
            throws SQLException {

        List<String> labels = new ArrayList<>();
        List<BigDecimal> invoicedSeries = new ArrayList<>();
        List<BigDecimal> receivedSeries = new ArrayList<>();

        if ("month".equals(period)) {
            LocalDate today = LocalDate.now();
            LocalDate startOfMonth = today.withDayOfMonth(1);
            LocalDate endOfMonth = today.withDayOfMonth(today.lengthOfMonth());

            BigDecimal[] weekBilled = new BigDecimal[]{
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO
            };
            BigDecimal[] weekPaid = new BigDecimal[]{
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO
            };

            String invWeekSql =
                    "SELECT FLOOR((DAY(invoice_date) - 1) / 7) AS wk, COALESCE(SUM(total_amount), 0) AS amt " +
                    "FROM invoices WHERE status <> 'Cancelled' AND invoice_date BETWEEN ? AND ? " +
                    "GROUP BY wk";
            try (PreparedStatement ps = con.prepareStatement(invWeekSql)) {
                ps.setDate(1, Date.valueOf(startOfMonth));
                ps.setDate(2, Date.valueOf(endOfMonth));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        int wk = Math.max(0, Math.min(4, rs.getInt("wk")));
                        weekBilled[wk] = rs.getBigDecimal("amt");
                    }
                }
            }

            String payWeekSql =
                    "SELECT FLOOR((DAY(payment_date) - 1) / 7) AS wk, COALESCE(SUM(amount), 0) AS amt " +
                    "FROM payments WHERE payment_date BETWEEN ? AND ? " +
                    "GROUP BY wk";
            try (PreparedStatement ps = con.prepareStatement(payWeekSql)) {
                ps.setDate(1, Date.valueOf(startOfMonth));
                ps.setDate(2, Date.valueOf(endOfMonth));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        int wk = Math.max(0, Math.min(4, rs.getInt("wk")));
                        weekPaid[wk] = rs.getBigDecimal("amt");
                    }
                }
            }

            for (int i = 0; i < 5; i++) {
                labels.add("Week " + (i + 1));
                invoicedSeries.add(weekBilled[i]);
                receivedSeries.add(weekPaid[i]);
            }
        } else {
            YearMonth current = YearMonth.now();
            List<YearMonth> months = new ArrayList<>();
            for (int i = 5; i >= 0; i--) {
                months.add(current.minusMonths(i));
            }

            LocalDate rangeStart = months.get(0).atDay(1);
            LocalDate rangeEnd = current.atEndOfMonth();

            Map<String, BigDecimal> billedByMonth = new HashMap<>();
            Map<String, BigDecimal> paidByMonth = new HashMap<>();

            String invMonthSql =
                    "SELECT DATE_FORMAT(invoice_date, '%Y-%m') AS ym, COALESCE(SUM(total_amount), 0) AS amt " +
                    "FROM invoices WHERE status <> 'Cancelled' AND invoice_date BETWEEN ? AND ? " +
                    "GROUP BY ym";
            try (PreparedStatement ps = con.prepareStatement(invMonthSql)) {
                ps.setDate(1, Date.valueOf(rangeStart));
                ps.setDate(2, Date.valueOf(rangeEnd));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        billedByMonth.put(rs.getString("ym"), rs.getBigDecimal("amt"));
                    }
                }
            }

            String payMonthSql =
                    "SELECT DATE_FORMAT(payment_date, '%Y-%m') AS ym, COALESCE(SUM(amount), 0) AS amt " +
                    "FROM payments WHERE payment_date BETWEEN ? AND ? " +
                    "GROUP BY ym";
            try (PreparedStatement ps = con.prepareStatement(payMonthSql)) {
                ps.setDate(1, Date.valueOf(rangeStart));
                ps.setDate(2, Date.valueOf(rangeEnd));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        paidByMonth.put(rs.getString("ym"), rs.getBigDecimal("amt"));
                    }
                }
            }

            for (YearMonth ym : months) {
                String key = ym.toString();
                labels.add(ym.format(MONTH_LABEL_FMT));
                invoicedSeries.add(billedByMonth.getOrDefault(key, BigDecimal.ZERO));
                receivedSeries.add(paidByMonth.getOrDefault(key, BigDecimal.ZERO));
            }
        }

        Map<String, Object> financialChart = new LinkedHashMap<>();
        financialChart.put("labels", labels);
        financialChart.put("invoiced", invoicedSeries);
        financialChart.put("received", receivedSeries);
        result.put("financialChart", financialChart);
    }

    private void populateRecentProjectsAndDeadlines(Connection con, Map<String, Object> result)
            throws SQLException {

        String recentSql =
                "SELECT p.project_id, p.project_name, p.expected_end_date, p.budget, p.status, c.client_name " +
                "FROM projects p " +
                "INNER JOIN clients c ON p.client_id = c.client_id " +
                "ORDER BY p.project_id DESC LIMIT 5";

        List<Map<String, Object>> recentProjects = new ArrayList<>();
        try (PreparedStatement ps = con.prepareStatement(recentSql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> item = new LinkedHashMap<>();
                int id = rs.getInt("project_id");
                String status = rs.getString("status");
                Date dueDate = rs.getDate("expected_end_date");

                item.put("projectId", id);
                item.put("projectCode", String.format("PRJ-%03d", id));
                item.put("projectName", rs.getString("project_name"));
                item.put("clientName", rs.getString("client_name"));
                item.put("dueDate", dueDate == null ? "—" : dueDate.toString());
                item.put("budget", rs.getBigDecimal("budget"));
                item.put("status", status);
                item.put("progress", progressForStatus(status));
                recentProjects.add(item);
            }
        }
        result.put("projects", recentProjects);
        result.put("recentProjects", recentProjects);

        String deadlinesSql =
                "SELECT p.project_id, p.project_name, p.expected_end_date, p.status, c.client_name " +
                "FROM projects p " +
                "INNER JOIN clients c ON p.client_id = c.client_id " +
                "WHERE p.expected_end_date IS NOT NULL AND p.status NOT IN ('Completed', 'Cancelled') " +
                "ORDER BY p.expected_end_date ASC LIMIT 5";

        List<Map<String, Object>> deadlines = new ArrayList<>();
        try (PreparedStatement ps = con.prepareStatement(deadlinesSql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> item = new LinkedHashMap<>();
                int id = rs.getInt("project_id");
                Date dueDate = rs.getDate("expected_end_date");
                item.put("projectId", id);
                item.put("projectCode", String.format("PRJ-%03d", id));
                item.put("projectName", rs.getString("project_name"));
                item.put("clientName", rs.getString("client_name"));
                item.put("dueDate", dueDate == null ? "—" : dueDate.toString());
                item.put("status", rs.getString("status"));
                deadlines.add(item);
            }
        }
        result.put("deadlines", deadlines);
    }

    private void populateRecentInvoices(Connection con, Map<String, Object> result)
            throws SQLException {

        String sql =
                "SELECT i.invoice_id, i.invoice_number, i.invoice_date, i.due_date, " +
                "i.total_amount, i.paid_amount, i.status, p.project_name, c.client_name " +
                "FROM invoices i " +
                "INNER JOIN projects p ON i.project_id = p.project_id " +
                "INNER JOIN clients c ON p.client_id = c.client_id " +
                "ORDER BY i.invoice_id DESC LIMIT 5";

        List<Map<String, Object>> recentInvoices = new ArrayList<>();
        try (PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> inv = new LinkedHashMap<>();
                BigDecimal total = rs.getBigDecimal("total_amount");
                BigDecimal paid = rs.getBigDecimal("paid_amount");
                BigDecimal balance = total.subtract(paid).max(BigDecimal.ZERO);

                inv.put("invoiceId", rs.getInt("invoice_id"));
                inv.put("invoiceNumber", rs.getString("invoice_number"));
                inv.put("projectName", rs.getString("project_name"));
                inv.put("clientName", rs.getString("client_name"));
                Date invDate = rs.getDate("invoice_date");
                inv.put("invoiceDate", invDate == null ? "" : invDate.toString());
                Date dueDate = rs.getDate("due_date");
                inv.put("dueDate", dueDate == null ? "—" : dueDate.toString());
                inv.put("totalAmount", total);
                inv.put("paidAmount", paid);
                inv.put("balance", balance);
                inv.put("status", rs.getString("status"));
                recentInvoices.add(inv);
            }
        }
        result.put("recentInvoices", recentInvoices);
    }
}
