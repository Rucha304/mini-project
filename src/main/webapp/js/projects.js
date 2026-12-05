(function () {
    "use strict";

    let projects = [];
    let clients = [];
    let managers = [];
    let editingProjectId = null;
    let viewingProjectId = null;

    const STATUS_CLASSES = {
        "Created": "status-created",
        "Planning": "status-planning",
        "In Progress": "status-progress",
        "On Hold": "status-hold",
        "Completed": "status-completed",
        "Cancelled": "status-cancelled"
    };

    const ALL_STATUSES = [
        "Created",
        "Planning",
        "In Progress",
        "On Hold",
        "Completed",
        "Cancelled"
    ];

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
            minimumFractionDigits: 0,
            maximumFractionDigits: 2
        });
    }

    function handleAuthRedirect(response) {
        if (response.status === 401) {
            window.location.href = "index.html";
            return true;
        }
        return false;
    }

    async function parseJsonSafe(response) {
        try {
            return await response.json();
        } catch (e) {
            return {};
        }
    }

    function showFeedback(type, message) {
        const banner = document.getElementById("pageFeedback");
        const text = document.getElementById("pageFeedbackText");
        banner.className = "feedback-banner show " + type;
        text.textContent = message;
    }

    function hideFeedback() {
        const banner = document.getElementById("pageFeedback");
        banner.className = "feedback-banner";
    }

    function setFormMessage(elementId, type, message) {
        const el = document.getElementById(elementId);
        el.className = "form-message" + (type ? " " + type : "");
        el.textContent = message || "";
    }

    function openModal(id) {
        document.getElementById(id).classList.add("show");
    }

    function closeModal(id) {
        document.getElementById(id).classList.remove("show");
    }

    function updateSummaryCards() {
        const total = projects.length;
        const active = projects.filter(p =>
            p.status !== "Completed" && p.status !== "Cancelled"
        ).length;
        const completed = projects.filter(p => p.status === "Completed").length;
        const budget = projects.reduce((sum, p) => sum + Number(p.budget || 0), 0);

        document.getElementById("statTotalProjects").textContent = total;
        document.getElementById("statActiveProjects").textContent = active;
        document.getElementById("statCompletedProjects").textContent = completed;
        document.getElementById("statTotalBudget").textContent = formatCurrency(budget);
    }

    function renderProjects() {
        const search = document.getElementById("projectSearch").value.trim().toLowerCase();
        const statusFilter = document.getElementById("statusFilter").value;

        const filtered = projects.filter(project => {
            const matchesSearch = !search ||
                String(project.projectId).includes(search) ||
                String(project.projectName || "").toLowerCase().includes(search) ||
                String(project.clientName || "").toLowerCase().includes(search) ||
                String(project.managerName || "").toLowerCase().includes(search);

            const matchesStatus = !statusFilter || project.status === statusFilter;
            return matchesSearch && matchesStatus;
        });

        document.getElementById("projectCount").textContent =
            filtered.length + (filtered.length === 1 ? " project" : " projects");

        const tbody = document.getElementById("projectTableBody");

        if (!filtered.length) {
            tbody.innerHTML = `
                <tr>
                    <td colspan="9" class="empty-state">
                        <i class="bi bi-folder-x"></i>
                        No projects match the current search or filter.
                    </td>
                </tr>`;
            return;
        }

        tbody.innerHTML = filtered.map(project => {
            const statusClass = STATUS_CLASSES[project.status] || "status-planning";
            const projectId = Number(project.projectId);
            return `
                <tr>
                    <td class="id-cell">#${projectId}</td>
                    <td><strong>${escapeHTML(project.projectName)}</strong></td>
                    <td>${escapeHTML(project.clientName || "—")}</td>
                    <td>${escapeHTML(project.managerName || "Unassigned")}</td>
                    <td>${escapeHTML(project.startDate || "—")}</td>
                    <td>${escapeHTML(project.expectedEndDate || "—")}</td>
                    <td>${formatCurrency(project.budget)}</td>
                    <td><span class="status ${statusClass}">${escapeHTML(project.status)}</span></td>
                    <td>
                        <div class="action-group">
                            <button type="button" class="secondary-btn" data-action="view" data-id="${projectId}">
                                <i class="bi bi-eye"></i> View
                            </button>
                            <button type="button" class="secondary-btn" data-action="edit" data-id="${projectId}">
                                <i class="bi bi-pencil"></i> Edit
                            </button>
                            <button type="button" class="danger-btn" data-action="delete" data-id="${projectId}">
                                <i class="bi bi-trash"></i> Delete
                            </button>
                        </div>
                    </td>
                </tr>`;
        }).join("");
    }

    async function loadProjects() {
        const tbody = document.getElementById("projectTableBody");
        tbody.innerHTML = `<tr><td colspan="9" class="empty-state">Loading projects...</td></tr>`;

        try {
            const response = await fetch("projects-data", { credentials: "same-origin" });
            if (handleAuthRedirect(response)) return;

            const data = await parseJsonSafe(response);
            if (!response.ok) {
                throw new Error(data.message || "Could not load projects.");
            }

            projects = Array.isArray(data) ? data : [];
            updateSummaryCards();
            renderProjects();
        } catch (error) {
            tbody.innerHTML = `
                <tr>
                    <td colspan="9" class="empty-state">
                        <i class="bi bi-exclamation-triangle"></i>
                        ${escapeHTML(error.message || "Failed to load projects.")}
                    </td>
                </tr>`;
            showFeedback("error", error.message || "Failed to load projects.");
        }
    }

    async function loadClients(selectedClientId) {
        try {
            const response = await fetch("clients-data", { credentials: "same-origin" });
            if (handleAuthRedirect(response)) return;
            if (!response.ok) throw new Error("Failed to load clients.");

            clients = await response.json();
            const select = document.getElementById("clientSelect");
            const previousValue = selectedClientId !== undefined ? String(selectedClientId || "") : select.value;

            select.innerHTML = '<option value="">Select Client</option>';
            clients.forEach(client => {
                const option = document.createElement("option");
                option.value = client.clientId;
                option.textContent = client.clientName;
                select.appendChild(option);
            });

            if (previousValue) {
                select.value = previousValue;
            }
        } catch (error) {
            console.error("Could not load clients:", error);
        }
    }

    async function loadManagers(selectedManagerId) {
        try {
            const response = await fetch("project-managers", { credentials: "same-origin" });
            if (handleAuthRedirect(response)) return;
            if (!response.ok) throw new Error("Failed to load managers.");

            managers = await response.json();
            const select = document.getElementById("managerSelect");
            const previousValue = selectedManagerId !== undefined ? String(selectedManagerId || "") : select.value;

            select.innerHTML = '<option value="">Unassigned</option>';
            managers.forEach(manager => {
                const option = document.createElement("option");
                option.value = manager.userId;
                option.textContent = manager.fullName + (manager.role ? " (" + manager.role + ")" : "");
                select.appendChild(option);
            });

            if (previousValue) {
                select.value = previousValue;
            }
        } catch (error) {
            console.error("Could not load project managers:", error);
        }
    }

    function openCreateProjectModal() {
        editingProjectId = null;
        document.getElementById("projectModalTitle").textContent = "Add New Project";
        document.getElementById("saveProjectBtn").textContent = "Save Project";
        document.getElementById("projectForm").reset();
        document.getElementById("projectStatus").value = "Planning";
        document.getElementById("projectBudget").value = "0";
        setFormMessage("projectFormMessage", "", "");
        loadClients("");
        loadManagers("");
        openModal("projectModal");
    }

    async function openEditProjectModal(projectId) {
        const project = projects.find(p => Number(p.projectId) === Number(projectId));
        if (!project) {
            showFeedback("error", "Project not found.");
            return;
        }

        editingProjectId = Number(project.projectId);
        document.getElementById("projectModalTitle").textContent = "Edit Project #" + editingProjectId;
        document.getElementById("saveProjectBtn").textContent = "Update Project";
        setFormMessage("projectFormMessage", "", "");

        await Promise.all([
            loadClients(project.clientId),
            loadManagers(project.managerId)
        ]);

        document.getElementById("projectName").value = project.projectName || "";
        document.getElementById("clientSelect").value = project.clientId || "";
        document.getElementById("managerSelect").value = project.managerId || "";
        document.getElementById("projectStatus").value = project.status || "Planning";
        document.getElementById("startDate").value = project.startDate || "";
        document.getElementById("expectedEndDate").value = project.expectedEndDate || "";
        document.getElementById("actualEndDate").value = project.actualEndDate || "";
        document.getElementById("projectBudget").value = project.budget != null ? project.budget : "0";
        document.getElementById("projectDescription").value = project.description || "";

        openModal("projectModal");
    }

    async function openProjectDetails(projectId) {
        viewingProjectId = Number(projectId);
        const body = document.getElementById("projectDetailBody");
        body.innerHTML = `<p class="empty-state">Loading project details...</p>`;
        openModal("projectDetailModal");

        try {
            const response = await fetch("projects-data?id=" + encodeURIComponent(projectId), {
                credentials: "same-origin"
            });
            if (handleAuthRedirect(response)) return;

            const project = await parseJsonSafe(response);
            if (!response.ok) {
                throw new Error(project.message || "Could not load project details.");
            }

            document.getElementById("detailModalTitle").textContent =
                "Project #" + Number(project.projectId) + " — " + project.projectName;

            const statusClass = STATUS_CLASSES[project.status] || "status-planning";
            const statusOptions = ALL_STATUSES.map(s =>
                `<option value="${s}"${s === project.status ? " selected" : ""}>${s}</option>`
            ).join("");

            body.innerHTML = `
                <div class="quick-status-bar">
                    <label for="quickStatusSelect">Quick Status Update:</label>
                    <select id="quickStatusSelect" class="filter-select">${statusOptions}</select>
                    <button type="button" class="primary-btn" id="quickStatusBtn" style="padding: 8px 14px;">
                        Update Status
                    </button>
                    <span id="quickStatusMsg" class="form-message" style="margin-top: 0;"></span>
                </div>

                <div class="detail-grid">
                    <div class="detail-item">
                        <small>Status</small>
                        <span class="status ${statusClass}">${escapeHTML(project.status)}</span>
                    </div>
                    <div class="detail-item">
                        <small>Budget</small>
                        <strong>${formatCurrency(project.budget)}</strong>
                    </div>
                    <div class="detail-item">
                        <small>Client</small>
                        <strong>${escapeHTML(project.clientName || "—")}</strong>
                        <p style="color:#65758b; margin-top:4px;">
                            ${escapeHTML(project.clientEmail || "No email")}
                            ${project.clientPhone ? " • " + escapeHTML(project.clientPhone) : ""}
                        </p>
                    </div>
                    <div class="detail-item">
                        <small>Project Manager</small>
                        <strong>${escapeHTML(project.managerName || "Unassigned")}</strong>
                    </div>
                    <div class="detail-item">
                        <small>Start Date</small>
                        <strong>${escapeHTML(project.startDate || "Not set")}</strong>
                    </div>
                    <div class="detail-item">
                        <small>Expected End Date</small>
                        <strong>${escapeHTML(project.expectedEndDate || "Not set")}</strong>
                    </div>
                    <div class="detail-item">
                        <small>Actual End Date</small>
                        <strong>${escapeHTML(project.actualEndDate || "Not set")}</strong>
                    </div>
                    <div class="detail-item">
                        <small>Created At</small>
                        <strong>${escapeHTML(project.createdAt || "—")}</strong>
                    </div>
                    <div class="detail-item full-width">
                        <small>Description</small>
                        <p>${escapeHTML(project.description || "No description provided.")}</p>
                    </div>
                    <div class="detail-item full-width">
                        <small>Linked ERP Records</small>
                        <div class="linked-summary">
                            <span class="linked-pill">Estimates: <strong>${Number(project.estimateCount || 0)}</strong></span>
                            <span class="linked-pill">Invoices: <strong>${Number(project.invoiceCount || 0)}</strong></span>
                            <span class="linked-pill">Designs: <strong>${Number(project.designCount || 0)}</strong></span>
                        </div>
                    </div>
                </div>`;

            document.getElementById("quickStatusBtn").addEventListener("click", async () => {
                const nextStatus = document.getElementById("quickStatusSelect").value;
                await updateQuickStatus(project.projectId, nextStatus);
            });

        } catch (error) {
            body.innerHTML = `<p class="empty-state">${escapeHTML(error.message)}</p>`;
        }
    }

    async function updateQuickStatus(projectId, nextStatus) {
        const msg = document.getElementById("quickStatusMsg");
        msg.className = "form-message";
        msg.textContent = "Updating...";

        try {
            const response = await fetch("projects-data", {
                method: "PUT",
                credentials: "same-origin",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ projectId: Number(projectId), status: nextStatus })
            });
            if (handleAuthRedirect(response)) return;

            const result = await parseJsonSafe(response);
            if (!response.ok) {
                throw new Error(result.message || "Could not update status.");
            }

            await loadProjects();
            await openProjectDetails(projectId);
            showFeedback("success", result.message || "Project status updated successfully.");
        } catch (error) {
            msg.className = "form-message error";
            msg.textContent = error.message;
        }
    }

    async function deleteProject(projectId) {
        const project = projects.find(p => Number(p.projectId) === Number(projectId));
        const label = project ? `"${project.projectName}" (#${projectId})` : `#${projectId}`;

        if (!confirm(`Are you sure you want to delete project ${label}? This action cannot be undone.`)) {
            return;
        }

        try {
            const response = await fetch("projects-data?id=" + encodeURIComponent(projectId), {
                method: "DELETE",
                credentials: "same-origin"
            });
            if (handleAuthRedirect(response)) return;

            const result = await parseJsonSafe(response);
            if (!response.ok) {
                throw new Error(result.message || "Could not delete project.");
            }

            showFeedback("success", result.message || "Project deleted successfully.");
            await loadProjects();
        } catch (error) {
            showFeedback("error", error.message || "Could not delete project.");
        }
    }

    async function handleProjectSubmit(event) {
        event.preventDefault();
        setFormMessage("projectFormMessage", "", "Saving...");

        const payload = {
            projectName: document.getElementById("projectName").value.trim(),
            clientId: document.getElementById("clientSelect").value,
            managerId: document.getElementById("managerSelect").value,
            status: document.getElementById("projectStatus").value,
            startDate: document.getElementById("startDate").value,
            expectedEndDate: document.getElementById("expectedEndDate").value,
            actualEndDate: document.getElementById("actualEndDate").value,
            budget: document.getElementById("projectBudget").value,
            description: document.getElementById("projectDescription").value.trim()
        };

        if (!payload.projectName || !payload.clientId) {
            setFormMessage("projectFormMessage", "error", "Project name and client are required.");
            return;
        }

        if (payload.budget !== "" && Number(payload.budget) < 0) {
            setFormMessage("projectFormMessage", "error", "Budget cannot be negative.");
            return;
        }

        if (payload.startDate && payload.expectedEndDate && payload.expectedEndDate < payload.startDate) {
            setFormMessage("projectFormMessage", "error", "Expected end date cannot be earlier than start date.");
            return;
        }

        if (payload.startDate && payload.actualEndDate && payload.actualEndDate < payload.startDate) {
            setFormMessage("projectFormMessage", "error", "Actual end date cannot be earlier than start date.");
            return;
        }

        const isEdit = editingProjectId !== null;
        if (isEdit) {
            payload.projectId = editingProjectId;
        }

        try {
            const response = await fetch("projects-data", {
                method: isEdit ? "PUT" : "POST",
                credentials: "same-origin",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify(payload)
            });
            if (handleAuthRedirect(response)) return;

            const result = await parseJsonSafe(response);
            if (!response.ok) {
                throw new Error(result.message || "Could not save project.");
            }

            closeModal("projectModal");
            showFeedback("success", result.message || (isEdit ? "Project updated successfully." : "Project saved successfully."));
            await loadProjects();
        } catch (error) {
            setFormMessage("projectFormMessage", "error", error.message || "Could not save project.");
        }
    }

    async function handleQuickClientSubmit(event) {
        event.preventDefault();
        setFormMessage("quickClientMessage", "", "Saving client...");

        const payload = {
            clientName: document.getElementById("qcName").value.trim(),
            email: document.getElementById("qcEmail").value.trim(),
            phone: document.getElementById("qcPhone").value.trim(),
            address: document.getElementById("qcAddress").value.trim()
        };

        if (!payload.clientName) {
            setFormMessage("quickClientMessage", "error", "Client name is required.");
            return;
        }

        try {
            const response = await fetch("clients-data", {
                method: "POST",
                credentials: "same-origin",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify(payload)
            });
            if (handleAuthRedirect(response)) return;

            const result = await parseJsonSafe(response);
            if (!response.ok) {
                throw new Error(result.message || "Could not save client.");
            }

            document.getElementById("quickClientForm").reset();
            closeModal("quickClientModal");
            await loadClients(result.clientId);
            setFormMessage("projectFormMessage", "success", "Client registered and selected.");
        } catch (error) {
            setFormMessage("quickClientMessage", "error", error.message || "Could not save client.");
        }
    }

    document.addEventListener("DOMContentLoaded", function () {
        // Sidebar & profile chrome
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

        document.getElementById("closeFeedbackBtn").addEventListener("click", hideFeedback);

        // Search & filter
        document.getElementById("projectSearch").addEventListener("input", renderProjects);
        document.getElementById("statusFilter").addEventListener("change", renderProjects);
        document.getElementById("globalSearch").addEventListener("input", function () {
            document.getElementById("projectSearch").value = this.value;
            renderProjects();
        });

        // Table action delegation
        document.getElementById("projectTableBody").addEventListener("click", function (event) {
            const button = event.target.closest("button[data-action]");
            if (!button) return;

            const action = button.getAttribute("data-action");
            const id = Number(button.getAttribute("data-id"));

            if (action === "view") {
                openProjectDetails(id);
            } else if (action === "edit") {
                openEditProjectModal(id);
            } else if (action === "delete") {
                deleteProject(id);
            }
        });

        // Modals
        document.getElementById("openAddProjectBtn").addEventListener("click", openCreateProjectModal);
        document.getElementById("closeProjectModalBtn").addEventListener("click", () => closeModal("projectModal"));
        document.getElementById("cancelProjectModalBtn").addEventListener("click", () => closeModal("projectModal"));

        document.getElementById("closeDetailModalBtn").addEventListener("click", () => closeModal("projectDetailModal"));
        document.getElementById("closeDetailFooterBtn").addEventListener("click", () => closeModal("projectDetailModal"));
        document.getElementById("editFromDetailBtn").addEventListener("click", () => {
            if (viewingProjectId !== null) {
                closeModal("projectDetailModal");
                openEditProjectModal(viewingProjectId);
            }
        });

        document.getElementById("openQuickClientBtn").addEventListener("click", () => {
            document.getElementById("quickClientForm").reset();
            setFormMessage("quickClientMessage", "", "");
            openModal("quickClientModal");
        });
        document.getElementById("closeQuickClientBtn").addEventListener("click", () => closeModal("quickClientModal"));
        document.getElementById("cancelQuickClientBtn").addEventListener("click", () => closeModal("quickClientModal"));

        // Close modal on overlay backdrop click
        ["projectModal", "projectDetailModal", "quickClientModal"].forEach(modalId => {
            document.getElementById(modalId).addEventListener("click", function (event) {
                if (event.target === this) {
                    closeModal(modalId);
                }
            });
        });

        document.getElementById("projectForm").addEventListener("submit", handleProjectSubmit);
        document.getElementById("quickClientForm").addEventListener("submit", handleQuickClientSubmit);

        // Initial load
        loadProjects();
        loadClients();
        loadManagers();
    });
})();
