(function () {
    "use strict";

    let activeType = "project-summary";

    const CURRENCY_COLUMNS = new Set([
        "Budget", "Total Budget", "Average Budget", "Estimated Cost",
        "Total Invoiced", "Total Invoiced (Active)", "Total Paid",
        "Total Amount", "Paid Amount", "Amount", "Total Amount Received",
        "Outstanding", "Total Outstanding", "Total Overdue"
    ]);

    const TAB_FILTER_CONFIG = {
        "project-summary": {
            showDates: true,
            showSearch: true,
            filterLabel: "Project Status",
            options: ["Created", "Planning", "In Progress", "On Hold", "Completed", "Cancelled"]
        },
        "project-status": {
            showDates: true,
            showSearch: false,
            filterLabel: null,
            options: []
        },
        "client-projects": {
            showDates: false,
            showSearch: true,
            filterLabel: null,
            options: []
        },
        "invoices": {
            showDates: true,
            showSearch: true,
            filterLabel: "Invoice Status",
            options: ["Draft", "Issued", "Partially Paid", "Paid", "Overdue", "Cancelled"]
        },
        "payments": {
            showDates: true,
            showSearch: true,
            filterLabel: "Payment Method",
            options: ["Cash", "Bank Transfer", "Cheque", "UPI", "Other"]
        },
        "outstanding": {
            showDates: true,
            showSearch: true,
            filterLabel: null,
            options: []
        }
    };

    function escapeHTML(value) {
        return String(value ?? "").replace(/[&<>"']/g, char => ({
            "&": "&amp;",
            "<": "&lt;",
            ">": "&gt;",
            '"': "&quot;",
            "'": "&#39;"
        })[char]);
    }

    function formatCurrency(value) {
        return "₹ " + Number(value || 0).toLocaleString("en-IN", {
            minimumFractionDigits: 2,
            maximumFractionDigits: 2
        });
    }

    function formatCellValue(column, value) {
        if (value === null || value === undefined || value === "") {
            return "—";
        }
        if (CURRENCY_COLUMNS.has(column)) {
            return formatCurrency(value);
        }
        if (column === "Share (%)") {
            return Number(value).toFixed(1) + "%";
        }
        return escapeHTML(value);
    }

    function showError(message) {
        const el = document.getElementById("reportError");
        if (!message) {
            el.classList.remove("show");
            el.textContent = "";
            return;
        }
        el.textContent = message;
        el.classList.add("show");
    }

    function configureFiltersForTab(type) {
        const cfg = TAB_FILTER_CONFIG[type] || TAB_FILTER_CONFIG["project-summary"];

        document.getElementById("fromDateWrap").style.display = cfg.showDates ? "flex" : "none";
        document.getElementById("toDateWrap").style.display = cfg.showDates ? "flex" : "none";
        document.getElementById("searchFilterWrap").style.display = cfg.showSearch ? "flex" : "none";

        const statusWrap = document.getElementById("statusFilterWrap");
        const statusSelect = document.getElementById("reportStatusFilter");

        if (cfg.filterLabel && cfg.options.length) {
            statusWrap.style.display = "flex";
            document.getElementById("statusFilterLabel").textContent = cfg.filterLabel;
            statusSelect.innerHTML = '<option value="">All</option>' +
                cfg.options.map(opt => `<option value="${escapeHTML(opt)}">${escapeHTML(opt)}</option>`).join("");
        } else {
            statusWrap.style.display = "none";
            statusSelect.innerHTML = '<option value="">All</option>';
        }
    }

    function buildQueryParams(extraFormat) {
        const params = new URLSearchParams();
        params.set("type", activeType);

        const cfg = TAB_FILTER_CONFIG[activeType];
        const fromDate = document.getElementById("fromDate").value;
        const toDate = document.getElementById("toDate").value;
        const status = document.getElementById("reportStatusFilter").value;
        const search = document.getElementById("reportSearch").value.trim();

        if (cfg.showDates && fromDate) params.set("fromDate", fromDate);
        if (cfg.showDates && toDate) params.set("toDate", toDate);
        if (cfg.filterLabel && status) params.set("status", status);
        if (cfg.showSearch && search) params.set("search", search);
        if (extraFormat) params.set("format", extraFormat);

        return params.toString();
    }

    function renderSummary(summaryObj) {
        const strip = document.getElementById("reportSummaryStrip");
        const entries = Object.entries(summaryObj || {});
        if (!entries.length) {
            strip.innerHTML = "";
            return;
        }

        strip.innerHTML = entries.map(([label, val]) => {
            const display = CURRENCY_COLUMNS.has(label) ? formatCurrency(val) : escapeHTML(val);
            return `
                <div class="summary-chip">
                    <small>${escapeHTML(label)}</small>
                    <strong>${display}</strong>
                </div>`;
        }).join("");
    }

    function renderTable(columns, rows) {
        const thead = document.getElementById("reportTableHead");
        const tbody = document.getElementById("reportTableBody");

        thead.innerHTML = `<tr>${columns.map(c => `<th>${escapeHTML(c)}</th>`).join("")}</tr>`;
        document.getElementById("reportRowCount").textContent =
            rows.length + (rows.length === 1 ? " record" : " records");

        if (!rows.length) {
            tbody.innerHTML = `
                <tr>
                    <td colspan="${Math.max(1, columns.length)}" class="empty-state">
                        <i class="bi bi-file-earmark-bar-graph"></i>
                        No records found for the selected report criteria.
                    </td>
                </tr>`;
            return;
        }

        tbody.innerHTML = rows.map(row => `
            <tr>
                ${columns.map(col => `<td>${formatCellValue(col, row[col])}</td>`).join("")}
            </tr>
        `).join("");
    }

    async function loadReport() {
        showError("");
        const tbody = document.getElementById("reportTableBody");
        tbody.innerHTML = `<tr><td class="empty-state">Loading report...</td></tr>`;

        const fromDate = document.getElementById("fromDate").value;
        const toDate = document.getElementById("toDate").value;
        if (fromDate && toDate && toDate < fromDate) {
            showError("End date cannot be earlier than start date.");
            tbody.innerHTML = `<tr><td class="empty-state">Please correct the date range.</td></tr>`;
            return;
        }

        try {
            const response = await fetch("reports-data?" + buildQueryParams(), {
                credentials: "same-origin"
            });

            if (response.status === 401) {
                window.location.href = "index.html";
                return;
            }

            const data = await response.json();
            if (!response.ok) {
                throw new Error(data.message || "Could not load report.");
            }

            document.getElementById("reportTitle").textContent = data.title || "Report";
            renderSummary(data.summary || {});
            renderTable(data.columns || [], data.rows || []);
        } catch (error) {
            showError(error.message || "Failed to load report.");
            tbody.innerHTML = `
                <tr>
                    <td class="empty-state">
                        <i class="bi bi-exclamation-triangle"></i>
                        ${escapeHTML(error.message || "Failed to load report.")}
                    </td>
                </tr>`;
        }
    }

    function exportCsv() {
        const fromDate = document.getElementById("fromDate").value;
        const toDate = document.getElementById("toDate").value;
        if (fromDate && toDate && toDate < fromDate) {
            showError("End date cannot be earlier than start date.");
            return;
        }
        window.location.href = "reports-data?" + buildQueryParams("csv");
    }

    document.addEventListener("DOMContentLoaded", function () {
        document.getElementById("menuToggle").addEventListener("click", () => {
            document.getElementById("sidebar").classList.toggle("open");
        });
        document.getElementById("profileToggle").addEventListener("click", () => {
            document.getElementById("profileDropdown").classList.toggle("show");
        });
        document.addEventListener("click", event => {
            if (!event.target.closest(".profile-section")) {
                document.getElementById("profileDropdown").classList.remove("show");
            }
        });
        document.getElementById("logoutButton").addEventListener("click", () => {
            window.location.href = "logout";
        });

        document.getElementById("reportTabs").addEventListener("click", function (event) {
            const btn = event.target.closest("button[data-type]");
            if (!btn) return;
            activeType = btn.getAttribute("data-type");

            document.querySelectorAll(".report-tab").forEach(t => t.classList.remove("active"));
            btn.classList.add("active");

            document.getElementById("fromDate").value = "";
            document.getElementById("toDate").value = "";
            document.getElementById("reportSearch").value = "";
            document.getElementById("globalSearch").value = "";

            configureFiltersForTab(activeType);
            loadReport();
        });

        document.getElementById("applyFiltersBtn").addEventListener("click", loadReport);
        document.getElementById("resetFiltersBtn").addEventListener("click", () => {
            document.getElementById("fromDate").value = "";
            document.getElementById("toDate").value = "";
            document.getElementById("reportStatusFilter").value = "";
            document.getElementById("reportSearch").value = "";
            document.getElementById("globalSearch").value = "";
            loadReport();
        });

        document.getElementById("globalSearch").addEventListener("input", function () {
            document.getElementById("reportSearch").value = this.value;
        });
        document.getElementById("globalSearch").addEventListener("keydown", function (event) {
            if (event.key === "Enter") loadReport();
        });
        document.getElementById("reportSearch").addEventListener("keydown", function (event) {
            if (event.key === "Enter") loadReport();
        });

        document.getElementById("exportCsvBtn").addEventListener("click", exportCsv);
        document.getElementById("printReportBtn").addEventListener("click", () => window.print());

        configureFiltersForTab(activeType);
        loadReport();
    });
})();
