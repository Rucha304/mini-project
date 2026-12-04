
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

    menuToggle.addEventListener("click", function () {
        sidebar.classList.toggle("open");
    });

    // PROFILE DROPDOWN
    const profileToggle = document.getElementById("profileToggle");
    const profileDropdown = document.getElementById("profileDropdown");

    profileToggle.addEventListener("click", function () {
        profileDropdown.classList.toggle("show");
    });

    document.addEventListener("click", function (event) {
        if (!event.target.closest(".profile-section")) {
            profileDropdown.classList.remove("show");
        }
    });

    // LOGOUT
    document.getElementById("logoutButton").addEventListener("click", function () {
        window.location.href = "logout";
    });

    // PROJECT PROGRESS CHART
    const costCanvas = document.getElementById("costChart");

    if (costCanvas) {
        new Chart(costCanvas, {
            type: "bar",
            data: {
                labels: ["Jan", "Feb", "Mar", "Apr", "May", "Jun"],
                datasets: [
                    {
                        label: "Estimated Cost (₹)",
                        data: [20, 25, 35, 30, 40, 45],
                        backgroundColor: "#08a6b2",
                        borderRadius: 3
                    },
                    {
                        label: "Actual Cost (₹)",
                        data: [15, 18, 25, 27, 33, 37],
                        backgroundColor: "#b8c4d0",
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
                        ticks: {
                            font: { size: 9 }
                        }
                    },
                    x: {
                        ticks: {
                            font: { size: 9 }
                        }
                    }
                }
            }
        });
    }

    // PROJECT COST STATUS CHART
    const costStatusCanvas = document.getElementById("projectCostChart");

    if (costStatusCanvas) {
        new Chart(costStatusCanvas, {
            type: "doughnut",
            data: {
                labels: [
                    "Estimated Cost",
                    "Actual Cost",
                    "Billed Amount",
                    "Pending Invoices"
                ],
                datasets: [{
                    data: [42, 31, 36, 11],
                    backgroundColor: [
                        "#08a6b2",
                        "#ff9f1c",
                        "#f25475",
                        "#3988e8"
                    ],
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

    // DASHBOARD SEARCH
    const searchInput = document.getElementById("globalSearch");

    searchInput.addEventListener("input", function () {
        const searchValue = this.value.toLowerCase();

        document.querySelectorAll(".menu-item").forEach(function (item) {
            const text = item.textContent.toLowerCase();
            item.style.opacity =
                text.includes(searchValue) || searchValue === "" ? "1" : "0.35";
        });
    });

    // LOAD DASHBOARD DATA
    loadDashboardData();

});


// LOAD DATA FROM JAVA SERVLET
async function loadDashboardData() {

    try {
        const response = await fetch("dashboard-data");

        if (!response.ok) {
            throw new Error("Dashboard data could not be loaded");
        }

        const data = await response.json();

        document.getElementById("activeProjects").textContent =
            data.activeProjects ?? 0;

        document.getElementById("completedProjects").textContent =
            data.completedProjects ?? 0;

        document.getElementById("totalProjectValue").textContent =
            "₹ " + Number(data.totalProjectValue ?? 0).toLocaleString("en-IN");

        document.getElementById("pendingInvoices").textContent =
            data.pendingInvoices ?? 0;

        document.getElementById("pendingPayments").textContent =
            "₹ " + Number(data.pendingPayments ?? 0).toLocaleString("en-IN");

        document.getElementById("totalBilled").textContent =
            "₹ " + Number(data.totalBilled ?? 0).toLocaleString("en-IN");

        document.getElementById("totalReceived").textContent =
            "₹ " + Number(data.totalReceived ?? 0).toLocaleString("en-IN");

        document.getElementById("paymentPending").textContent =
            "₹ " + Number(data.pendingPayments ?? 0).toLocaleString("en-IN");

        document.getElementById("overdueAmount").textContent =
            "₹ " + Number(data.overdueAmount ?? 0).toLocaleString("en-IN");

        if (data.fullName) {
            document.getElementById("userName").textContent = data.fullName;
            document.getElementById("welcomeName").textContent =
                data.fullName.split(" ")[0];
        }

        if (data.role) {
            document.getElementById("userRole").textContent = data.role;
        }

        displayProjectProgress(data.projects || []);
        displayDeadlines(data.deadlines || []);
        displayActivities(data.activities || []);

    } catch (error) {
        console.error("Dashboard loading error:", error);

        document.getElementById("projectProgressList").innerHTML =
            '<p class="empty-message">Dashboard data is not connected yet.</p>';

        document.getElementById("deadlineTable").innerHTML =
            '<tr><td colspan="4">Dashboard data is not connected yet.</td></tr>';

        document.getElementById("activityList").innerHTML =
            '<p class="empty-message">No activity data available.</p>';
    }
}


// DISPLAY PROJECT PROGRESS
function displayProjectProgress(projects) {

    const container = document.getElementById("projectProgressList");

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
                    <span>${escapeHTML(project.projectName)}</span>
                    <strong>${progress}%</strong>
                </div>
                <div class="progress-track">
                    <div class="progress-fill" style="width:${progress}%"></div>
                </div>
            </div>
        `;
    }).join("");
}


// DISPLAY PROJECT DEADLINES
function displayDeadlines(projects) {

    const tbody = document.getElementById("deadlineTable");

    if (!projects.length) {
        tbody.innerHTML =
            '<tr><td colspan="4">No upcoming deadlines.</td></tr>';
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


// DISPLAY RECENT ACTIVITIES
function displayActivities(activities) {

    const container = document.getElementById("activityList");

    if (!activities.length) {
        container.innerHTML =
            '<p class="empty-message">No recent activities.</p>';
        return;
    }

    container.innerHTML = activities.slice(0, 5).map(activity => `
        <div class="activity-item">
            <div class="activity-icon">
                <i class="bi bi-clock-history"></i>
            </div>
            <div class="activity-text">
                ${escapeHTML(activity.description)}
                <small>${escapeHTML(activity.userName || "System")}</small>
            </div>
            <span class="activity-time">${escapeHTML(activity.time || "")}</span>
        </div>
    `).join("");
}


// SAFELY DISPLAY TEXT FROM DATABASE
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
