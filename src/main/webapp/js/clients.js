(function () {
    "use strict";

    let clients = [];
    let editingClientId = null;
    let viewingClientId = null;

    const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
    const PHONE_REGEX = /^[+]?[0-9\s\-()]{7,20}$/;

    const STATUS_CLASSES = {
        "Created": "status-created",
        "Planning": "status-planning",
        "In Progress": "status-progress",
        "On Hold": "status-hold",
        "Completed": "status-completed",
        "Cancelled": "status-cancelled"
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
        document.getElementById("pageFeedback").className = "feedback-banner";
    }

    function setFormMessage(type, message) {
        const el = document.getElementById("clientFormMessage");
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
        const total = clients.length;
        const withProjects = clients.filter(c => Number(c.projectCount || 0) > 0).length;
        const totalProjects = clients.reduce((sum, c) => sum + Number(c.projectCount || 0), 0);

        document.getElementById("statTotalClients").textContent = total;
        document.getElementById("statClientsWithProjects").textContent = withProjects;
        document.getElementById("statLinkedProjects").textContent = totalProjects;
    }

    function renderClients() {
        const search = document.getElementById("clientSearch").value.trim().toLowerCase();

        const filtered = clients.filter(client => {
            if (!search) return true;
            return String(client.clientId).includes(search) ||
                String(client.clientName || "").toLowerCase().includes(search) ||
                String(client.email || "").toLowerCase().includes(search) ||
                String(client.phone || "").toLowerCase().includes(search) ||
                String(client.address || "").toLowerCase().includes(search);
        });

        document.getElementById("clientCount").textContent =
            filtered.length + (filtered.length === 1 ? " client" : " clients");

        const tbody = document.getElementById("clientTableBody");

        if (!filtered.length) {
            tbody.innerHTML = `
                <tr>
                    <td colspan="7" class="empty-state">
                        <i class="bi bi-people"></i>
                        No clients found.
                    </td>
                </tr>`;
            return;
        }

        tbody.innerHTML = filtered.map(client => {
            const clientId = Number(client.clientId);
            const projectCount = Number(client.projectCount || 0);
            const pillClass = projectCount === 0 ? "project-count-pill zero" : "project-count-pill";
            const countLabel = projectCount + (projectCount === 1 ? " project" : " projects");

            return `
                <tr>
                    <td class="id-cell">#${clientId}</td>
                    <td><strong>${escapeHTML(client.clientName)}</strong></td>
                    <td>${escapeHTML(client.email || "—")}</td>
                    <td>${escapeHTML(client.phone || "—")}</td>
                    <td>${escapeHTML(client.address || "—")}</td>
                    <td><span class="${pillClass}">${countLabel}</span></td>
                    <td>
                        <div class="action-group">
                            <button type="button" class="secondary-btn" data-action="view" data-id="${clientId}">
                                <i class="bi bi-eye"></i> View
                            </button>
                            <button type="button" class="secondary-btn" data-action="edit" data-id="${clientId}">
                                <i class="bi bi-pencil"></i> Edit
                            </button>
                            <button type="button" class="danger-btn" data-action="delete" data-id="${clientId}">
                                <i class="bi bi-trash"></i> Delete
                            </button>
                        </div>
                    </td>
                </tr>`;
        }).join("");
    }

    async function loadClients() {
        const tbody = document.getElementById("clientTableBody");
        tbody.innerHTML = `<tr><td colspan="7" class="empty-state">Loading clients...</td></tr>`;

        try {
            const response = await fetch("clients-data", { credentials: "same-origin" });
            if (handleAuthRedirect(response)) return;

            const data = await parseJsonSafe(response);
            if (!response.ok) {
                throw new Error(data.message || "Could not load clients.");
            }

            clients = Array.isArray(data) ? data : [];
            updateSummaryCards();
            renderClients();
        } catch (error) {
            tbody.innerHTML = `
                <tr>
                    <td colspan="7" class="empty-state">
                        <i class="bi bi-exclamation-triangle"></i>
                        ${escapeHTML(error.message || "Failed to load clients.")}
                    </td>
                </tr>`;
            showFeedback("error", error.message || "Failed to load clients.");
        }
    }

    function openCreateClientModal() {
        editingClientId = null;
        document.getElementById("clientModalTitle").textContent = "Add New Client";
        document.getElementById("saveClientBtn").textContent = "Save Client";
        document.getElementById("clientForm").reset();
        setFormMessage("", "");
        openModal("clientModal");
    }

    function openEditClientModal(clientId) {
        const client = clients.find(c => Number(c.clientId) === Number(clientId));
        if (!client) {
            showFeedback("error", "Client not found.");
            return;
        }

        editingClientId = Number(client.clientId);
        document.getElementById("clientModalTitle").textContent = "Edit Client #" + editingClientId;
        document.getElementById("saveClientBtn").textContent = "Update Client";
        setFormMessage("", "");

        document.getElementById("clientName").value = client.clientName || "";
        document.getElementById("clientEmail").value = client.email || "";
        document.getElementById("clientPhone").value = client.phone || "";
        document.getElementById("clientAddress").value = client.address || "";

        openModal("clientModal");
    }

    async function openClientDetails(clientId) {
        viewingClientId = Number(clientId);
        const body = document.getElementById("clientDetailBody");
        body.innerHTML = `<p class="empty-state">Loading client details...</p>`;
        openModal("clientDetailModal");

        try {
            const response = await fetch("clients-data?id=" + encodeURIComponent(clientId), {
                credentials: "same-origin"
            });
            if (handleAuthRedirect(response)) return;

            const client = await parseJsonSafe(response);
            if (!response.ok) {
                throw new Error(client.message || "Could not load client details.");
            }

            document.getElementById("clientDetailTitle").textContent =
                "Client #" + Number(client.clientId) + " — " + client.clientName;

            const linkedProjects = Array.isArray(client.projects) ? client.projects : [];
            const projectsHtml = linkedProjects.length
                ? `
                    <table class="linked-projects-table">
                        <thead>
                            <tr>
                                <th>ID</th>
                                <th>Project Name</th>
                                <th>Budget</th>
                                <th>Status</th>
                            </tr>
                        </thead>
                        <tbody>
                            ${linkedProjects.map(p => {
                                const cls = STATUS_CLASSES[p.status] || "status-planning";
                                return `
                                    <tr>
                                        <td>#${Number(p.projectId)}</td>
                                        <td><strong>${escapeHTML(p.projectName)}</strong></td>
                                        <td>${formatCurrency(p.budget)}</td>
                                        <td><span class="status ${cls}">${escapeHTML(p.status)}</span></td>
                                    </tr>`;
                            }).join("")}
                        </tbody>
                    </table>`
                : `<p style="color:#65758b; margin-top:6px;">No projects linked to this client yet.</p>`;

            body.innerHTML = `
                <div class="detail-grid">
                    <div class="detail-item">
                        <small>Client Name</small>
                        <strong>${escapeHTML(client.clientName)}</strong>
                    </div>
                    <div class="detail-item">
                        <small>Email</small>
                        <strong>${escapeHTML(client.email || "Not provided")}</strong>
                    </div>
                    <div class="detail-item">
                        <small>Phone</small>
                        <strong>${escapeHTML(client.phone || "Not provided")}</strong>
                    </div>
                    <div class="detail-item">
                        <small>Registered At</small>
                        <strong>${escapeHTML(client.createdAt || "—")}</strong>
                    </div>
                    <div class="detail-item full-width">
                        <small>Address</small>
                        <p>${escapeHTML(client.address || "No address provided.")}</p>
                    </div>
                    <div class="detail-item full-width">
                        <small>Associated Projects (${linkedProjects.length})</small>
                        ${projectsHtml}
                    </div>
                </div>`;

        } catch (error) {
            body.innerHTML = `<p class="empty-state">${escapeHTML(error.message)}</p>`;
        }
    }

    async function deleteClient(clientId) {
        const client = clients.find(c => Number(c.clientId) === Number(clientId));
        const label = client ? `"${client.clientName}" (#${clientId})` : `#${clientId}`;

        if (!confirm(`Are you sure you want to delete client ${label}?`)) {
            return;
        }

        try {
            const response = await fetch("clients-data?id=" + encodeURIComponent(clientId), {
                method: "DELETE",
                credentials: "same-origin"
            });
            if (handleAuthRedirect(response)) return;

            const result = await parseJsonSafe(response);
            if (!response.ok) {
                throw new Error(result.message || "Could not delete client.");
            }

            showFeedback("success", result.message || "Client deleted successfully.");
            await loadClients();
        } catch (error) {
            showFeedback("error", error.message || "Could not delete client.");
        }
    }

    async function handleClientSubmit(event) {
        event.preventDefault();
        setFormMessage("", "Saving...");

        const payload = {
            clientName: document.getElementById("clientName").value.trim(),
            email: document.getElementById("clientEmail").value.trim(),
            phone: document.getElementById("clientPhone").value.trim(),
            address: document.getElementById("clientAddress").value.trim()
        };

        if (!payload.clientName) {
            setFormMessage("error", "Client name is required.");
            return;
        }

        if (payload.email && !EMAIL_REGEX.test(payload.email)) {
            setFormMessage("error", "Please enter a valid email address.");
            return;
        }

        if (payload.phone && !PHONE_REGEX.test(payload.phone)) {
            setFormMessage("error", "Please enter a valid phone number (7-20 digits/characters).");
            return;
        }

        const isEdit = editingClientId !== null;
        if (isEdit) {
            payload.clientId = editingClientId;
        }

        try {
            const response = await fetch("clients-data", {
                method: isEdit ? "PUT" : "POST",
                credentials: "same-origin",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify(payload)
            });
            if (handleAuthRedirect(response)) return;

            const result = await parseJsonSafe(response);
            if (!response.ok) {
                throw new Error(result.message || "Could not save client.");
            }

            closeModal("clientModal");
            showFeedback("success", result.message || (isEdit ? "Client updated successfully." : "Client saved successfully."));
            await loadClients();
        } catch (error) {
            setFormMessage("error", error.message || "Could not save client.");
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

        // Search
        document.getElementById("clientSearch").addEventListener("input", renderClients);
        document.getElementById("globalSearch").addEventListener("input", function () {
            document.getElementById("clientSearch").value = this.value;
            renderClients();
        });

        // Table action delegation
        document.getElementById("clientTableBody").addEventListener("click", function (event) {
            const button = event.target.closest("button[data-action]");
            if (!button) return;

            const action = button.getAttribute("data-action");
            const id = Number(button.getAttribute("data-id"));

            if (action === "view") {
                openClientDetails(id);
            } else if (action === "edit") {
                openEditClientModal(id);
            } else if (action === "delete") {
                deleteClient(id);
            }
        });

        // Modals
        document.getElementById("openAddClientBtn").addEventListener("click", openCreateClientModal);
        document.getElementById("closeClientModalBtn").addEventListener("click", () => closeModal("clientModal"));
        document.getElementById("cancelClientModalBtn").addEventListener("click", () => closeModal("clientModal"));

        document.getElementById("closeClientDetailBtn").addEventListener("click", () => closeModal("clientDetailModal"));
        document.getElementById("closeClientDetailFooterBtn").addEventListener("click", () => closeModal("clientDetailModal"));
        document.getElementById("editFromClientDetailBtn").addEventListener("click", () => {
            if (viewingClientId !== null) {
                closeModal("clientDetailModal");
                openEditClientModal(viewingClientId);
            }
        });

        ["clientModal", "clientDetailModal"].forEach(modalId => {
            document.getElementById(modalId).addEventListener("click", function (event) {
                if (event.target === this) {
                    closeModal(modalId);
                }
            });
        });

        document.getElementById("clientForm").addEventListener("submit", handleClientSubmit);

        // Initial load
        loadClients();
    });
})();
