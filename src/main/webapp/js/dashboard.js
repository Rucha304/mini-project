let financialChartInstance = null;
let statusChartInstance = null;

document.addEventListener("DOMContentLoaded", function () {

    // CURRENT DATE
    const dateElement = document.getElementById("currentDate");
    if (dateElement) {
        dateElement.textContent = new Date().toLocaleDateString("en-IN", {
            weekday: "long",
            day: "numeric",
            month: "long",
            year: "numeric"
        });
    }

    // SIDEBAR TOGGLE
    const menuToggle = document.getElementById("menuToggle");
    const sidebar = document.getElementById("sidebar");
    if (menuToggle && sidebar) {
        menuToggle.addEventListener("click", function () {
            sidebar.classList.toggle("open");
        });
    }

    // PROFILE DROPDOWN
    const profileToggle = document.getElementById("profileToggle");
    const profileDropdown = document.getElementById("profileDropdown");
    if (profileToggle && profileDropdown) {
        profileToggle.addEventListener("click", function () {
            profileDropdown.classList.toggle("show");
        });

        document.addEventListener("click", function (event) {
            if (!event.target.closest(".profile-section")) {
                profileDropdown.classList.remove("show");
            }
        });
    }

    // LOGOUT
    const logoutBtn = document.getElementById("logoutButton");
    if (logoutBtn) {
        logoutBtn.addEventListener("click", function () {
            window.location.href = "logout";
        });
    }

    // DASHBOARD SIDEBAR SEARCH
    const searchInput = document.getElementById("globalSearch");
    if (searchInput) {
        searchInput.addEventListener("input", function () {
            const searchValue = this.value.toLowerCase();
            document.querySelectorAll(".menu-item").forEach(function (item) {
                const text = item.textContent.toLowerCase();
                item.style.opacity =
                    text.includes(searchValue) || searchValue === "" ? "1" : "0.35";
            });
        });
    }

    // PERIOD SELECTOR FOR FINANCIAL CHART
    const costPeriod = document.getElementById("costPeriod");
    if (costPeriod) {
        costPeriod.addEventListener("change", function () {
            loadDashboardData(this.value);
        });
    }

    // LOAD LIVE DASHBOARD DATA
    loadDashboardData(costPeriod ? costPeriod.value : "year");
});

function formatCurrency(value) {
    return "₹ " + Number(value || 0).toLocaleString("en-IN", {
        minimumFractionDigits: 0,
        maximumFractionDigits: 2
    });
}

async function loadDashboardData(period = "year") {
    try {
        const response = await fetch("dashboard-data?period=" + encodeURIComponent(period), {
            credentials: "same-origin"
        });

        if (response.status === 401) {
            window.location.href = "index.html";
            return;
        }

        if (!response.ok) {
            throw new Error("Dashboard data could not be loaded.");
        }

        const data = await response.json();

        // KPI CARDS & FINANCIAL SUMMARY
        setText("totalProjects", data.totalProjects ?? 0);
        setText("activeProjects", data.activeProjects ?? 0);
        setText("completedProjects", data.completedProjects ?? 0);
        setText("totalClients", data.totalClients ?? 0);
        setText("totalEstimates", data.totalEstimates ?? 0);
        setText("totalInvoices", data.totalInvoices ?? 0);
        setText("pendingInvoices", data.pendingInvoices ?? 0);
        setText("totalProjectValue", formatCurrency(data.totalProjectValue));
        setText("totalBilled", formatCurrency(data.totalBilled));
        setText("totalReceived", formatCurrency(data.totalPaymentsReceived ?? data.totalReceived));
        setText("pendingPayments", formatCurrency(data.outstandingAmount ?? data.pendingPayments));
        setText("paymentPending", formatCurrency(data.outstandingAmount ?? data.pendingPayments));
        setText("overdueAmount", formatCurrency(data.overdueAmount));

        if (data.fullName) {
            setText("userName", data.fullName);
            setText("welcomeName", data.fullName.split(" ")[0]);
        }

        if (data.role) {
            setText("userRole", data.role);
        }

        renderFinancialChart(data.financialChart || {});
        renderProjectStatusChart(data.projectStatusDistribution || {});
        displayRecentProjects(data.recentProjects || data.projects || []);
        displayDeadlines(data.deadlines || []);
        displayRecentInvoices(data.recentInvoices || []);

    } catch (error) {
        console.error("Dashboard loading error:", error);

        const progressList = document.getElementById("projectProgressList");
        if (progressList) {
            progressList.innerHTML =
                '<p class="empty-message">Unable to load dashboard data right now.</p>';
        }

        const deadlineTable = document.getElementById("deadlineTable");
        if (deadlineTable) {
            deadlineTable.innerHTML =
                '<tr><td colspan="4">Unable to load project deadlines.</td></tr>';
        }

        const invoicesList = document.getElementById("recentInvoicesList");
        if (invoicesList) {
            invoicesList.innerHTML =
                '<p class="empty-message">Unable to load recent invoices.</p>';
        }
    }
}

function setText(id, value) {
    const el = document.getElementById(id);
    if (el) {
        el.textContent = value;
    }
}

function renderFinancialChart(chartData) {
    const canvas = document.getElementById("costChart");
    if (!canvas || typeof Chart === "undefined") {
        return;
    }

    if (financialChartInstance) {
        financialChartInstance.destroy();
    }

    const labels = Array.isArray(chartData.labels) ? chartData.labels : [];
    const invoiced = Array.isArray(chartData.invoiced) ? chartData.invoiced.map(Number) : [];
    const received = Array.isArray(chartData.received) ? chartData.received.map(Number) : [];

    financialChartInstance = new Chart(canvas, {
        type: "bar",
        data: {
            labels: labels,
            datasets: [
                {
                    label: "Invoiced (₹)",
                    data: invoiced,
                    backgroundColor: "#08a6b2",
                    borderRadius: 3
                },
                {
                    label: "Payments Received (₹)",
                    data: received,
                    backgroundColor: "#32c48d",
                    borderRadius: 3
                }
            ]
        },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            plugins: {
                legend: {
                    position: "top",
                    labels: {
                        boxWidth: 10,
                        font: { size: 10 }
                    }
                }
            },
            scales: {
                y: {
                    beginAtZero: true,
                    ticks: { font: { size: 9 } }
                },
                x: {
                    ticks: { font: { size: 9 } }
                }
            }
        }
    });
}

function renderProjectStatusChart(distribution) {
    const canvas = document.getElementById("projectCostChart");
    if (!canvas || typeof Chart === "undefined") {
        return;
    }

    if (statusChartInstance) {
        statusChartInstance.destroy();
    }

    const statuses = [
        "Created",
        "Planning",
        "In Progress",
        "On Hold",
        "Completed",
        "Cancelled"
    ];
    const counts = statuses.map(s => Number(distribution[s] || 0));
    const hasAny = counts.some(c => c > 0);

    statusChartInstance = new Chart(canvas, {
        type: "doughnut",
        data: {
            labels: hasAny ? statuses : ["No Projects"],
            datasets: [{
                data: hasAny ? counts : [1],
                backgroundColor: hasAny
                    ? ["#9aa5b1", "#3988e8", "#08a6b2", "#ff9f1c", "#32c48d", "#9b6bc2"]
                    : ["#e4e9ef"],
                borderWidth: 2,
                borderColor: "#ffffff"
            }]
        },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            cutout: "62%",
            plugins: {
                legend: {
                    position: "bottom",
                    labels: {
                        boxWidth: 10,
                        font: { size: 9 }
                    }
                }
            }
        }
    });
}

function displayRecentProjects(projects) {
    const container = document.getElementById("projectProgressList");
    if (!container) return;

    if (!projects.length) {
        container.innerHTML =
            '<p class="empty-message">No projects available yet.</p>';
        return;
    }

    container.innerHTML = projects.slice(0, 5).map(project => {
        const progress = Math.max(0, Math.min(100, Number(project.progress || 0)));
        return `
            <div class="progress-item">
                <div class="progress-label">
                    <span>${escapeHTML(project.projectName)} <small style="color:#65758b;">(${escapeHTML(project.status)})</small></span>
                    <strong>${progress}%</strong>
                </div>
                <div class="progress-track">
                    <div class="progress-fill" style="width:${progress}%"></div>
                </div>
            </div>
        `;
    }).join("");
}

function displayDeadlines(projects) {
    const tbody = document.getElementById("deadlineTable");
    if (!tbody) return;

    if (!projects.length) {
        tbody.innerHTML =
            '<tr><td colspan="4">No upcoming active deadlines.</td></tr>';
        return;
    }

    tbody.innerHTML = projects.slice(0, 5).map(project => `
        <tr>
            <td>${escapeHTML(project.projectCode)}</td>
            <td>${escapeHTML(project.projectName)}</td>
            <td>${escapeHTML(project.dueDate)}</td>
            <td><span class="status-pill">${escapeHTML(project.status)}</span></td>
        </tr>
    `).join("");
}

function displayRecentInvoices(invoices) {
    const container = document.getElementById("recentInvoicesList");
    if (!container) return;

    if (!invoices.length) {
        container.innerHTML =
            '<p class="empty-message">No invoices recorded yet.</p>';
        return;
    }

    container.innerHTML = invoices.slice(0, 5).map(inv => `
        <div class="activity-item">
            <div class="activity-icon">
                <i class="bi bi-receipt"></i>
            </div>
            <div class="activity-text">
                <strong>${escapeHTML(inv.invoiceNumber)}</strong> — ${escapeHTML(inv.projectName)}
                <small>${escapeHTML(inv.clientName)} • ${escapeHTML(inv.status)} • Balance: ${formatCurrency(inv.balance)}</small>
            </div>
            <span class="activity-time">${formatCurrency(inv.totalAmount)}</span>
        </div>
    `).join("");
}

function escapeHTML(value) {
    return String(value ?? "").replace(/[&<>"']/g, function (character) {
        return {
            "&": "&amp;",
            "<": "&lt;",
            ">": "&gt;",
            '"': "&quot;",
            "'": "&#039;"
        }[character];
    });
}
