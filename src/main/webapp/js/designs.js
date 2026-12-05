let allDesigns = [];
let allProjects = [];
let allStaff = [];
let editingDesignId = null;
let viewingDesignId = null;

function escapeHTML(value) {
    return String(value ?? "").replace(/[&<>"']/g, char => ({
        "&": "&amp;",
        "<": "&lt;",
        ">": "&gt;",
        '"': "&quot;",
        "'": "&#039;"
    })[char]);
}

function showFeedback(message, type = "success") {
    const banner = document.getElementById("pageFeedback");
    const text = document.getElementById("pageFeedbackText");
    banner.className = "feedback-banner show " + type;
    text.textContent = message;
}

function hideFeedback() {
    document.getElementById("pageFeedback").className = "feedback-banner";
}

function setFormMessage(message, type = "") {
    const el = document.getElementById("designFormMessage");
    el.textContent = message;
    el.className = type ? "form-message " + type : "form-message";
}

function statusClass(status) {
    return "status-pill status-" + String(status || "Draft").toLowerCase().replace(/\s+/g, "-");
}

function handleUnauthorized(response) {
    if (response.status === 401) {
        window.location.href = "index.html";
        return true;
    }
    return false;
}

// SHELL EVENTS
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

// LOAD LOOKUPS
async function loadCurrentProfile() {
    try {
        const res = await fetch("users-data?me=true", { credentials: "same-origin" });
        if (res.ok) {
            const me = await res.json();
            document.getElementById("userName").textContent = me.fullName || "BuildSync User";
            document.getElementById("userRole").textContent = me.role || "User";
        }
    } catch (e) {
        // Non-critical display enhancement
    }
}

async function loadProjects() {
    try {
        const response = await fetch("projects-data", { credentials: "same-origin" });
        if (handleUnauthorized(response)) return;
        if (!response.ok) return;

        allProjects = await response.json();
        const modalSelect = document.getElementById("designProjectId");
        const filterSelect = document.getElementById("projectFilter");

        modalSelect.innerHTML = '<option value="">Select Project</option>';
        filterSelect.innerHTML = '<option value="">All Projects</option>';

        allProjects.forEach(p => {
            const label = p.projectName + (p.clientName ? " — " + p.clientName : "");
            const opt1 = document.createElement("option");
            opt1.value = p.projectId;
            opt1.textContent = label;
            modalSelect.appendChild(opt1);

            const opt2 = document.createElement("option");
            opt2.value = p.projectId;
            opt2.textContent = p.projectName;
            filterSelect.appendChild(opt2);
        });
    } catch (error) {
        console.error("Project lookup error:", error);
    }
}

async function loadStaff() {
    try {
        const response = await fetch("project-managers", { credentials: "same-origin" });
        if (handleUnauthorized(response)) return;
        if (!response.ok) return;

        allStaff = await response.json();
        const subSelect = document.getElementById("designSubmittedBy");
        const revSelect = document.getElementById("designReviewedBy");

        subSelect.innerHTML = '<option value="">Current Signed-In User</option>';
        revSelect.innerHTML = '<option value="">Not Assigned</option>';

        allStaff.forEach(u => {
            const label = u.fullName + (u.role ? " (" + u.role + ")" : "");
            const opt1 = document.createElement("option");
            opt1.value = u.userId;
            opt1.textContent = label;
            subSelect.appendChild(opt1);

            const opt2 = document.createElement("option");
            opt2.value = u.userId;
            opt2.textContent = label;
            revSelect.appendChild(opt2);
        });
    } catch (error) {
        console.error("Staff lookup error:", error);
    }
}

// LOAD DESIGNS
async function loadDesigns() {
    const tbody = document.getElementById("designTableBody");
    try {
        const response = await fetch("designs-data", { credentials: "same-origin" });
        if (handleUnauthorized(response)) return;

        const data = await response.json();
        if (!response.ok) {
            throw new Error(data.message || "Could not load designs.");
        }

        allDesigns = Array.isArray(data) ? data : [];
        updateStats();
        applyFilters();
    } catch (error) {
        console.error("Design loading error:", error);
        tbody.innerHTML = `
            <tr>
                <td colspan="7" class="empty-state">
                    Unable to load designs. Please refresh or check your session.
                </td>
            </tr>
        `;
    }
}

function updateStats() {
    const total = allDesigns.length;
    const approved = allDesigns.filter(d => d.status === "Approved").length;
    const inReview = allDesigns.filter(d =>
        d.status === "Submitted" || d.status === "Under Review"
    ).length;
    const draftOrRev = allDesigns.filter(d =>
        d.status === "Draft" || d.status === "Revision Required"
    ).length;

    document.getElementById("statTotalDesigns").textContent = total;
    document.getElementById("statApprovedDesigns").textContent = approved;
    document.getElementById("statReviewDesigns").textContent = inReview;
    document.getElementById("statDraftDesigns").textContent = draftOrRev;
}

function applyFilters() {
    const term = document.getElementById("designSearch").value.trim().toLowerCase();
    const projectFilter = document.getElementById("projectFilter").value;
    const statusFilter = document.getElementById("statusFilter").value;

    const filtered = allDesigns.filter(d => {
        const matchesTerm = !term ||
            String(d.designName || "").toLowerCase().includes(term) ||
            String(d.projectName || "").toLowerCase().includes(term) ||
            String(d.clientName || "").toLowerCase().includes(term) ||
            String(d.version || "").toLowerCase().includes(term) ||
            String(d.filePath || "").toLowerCase().includes(term) ||
            String(d.submittedByName || "").toLowerCase().includes(term) ||
            String(d.reviewedByName || "").toLowerCase().includes(term);

        const matchesProject = !projectFilter || String(d.projectId) === String(projectFilter);
        const matchesStatus = !statusFilter || d.status === statusFilter;

        return matchesTerm && matchesProject && matchesStatus;
    });

    renderDesigns(filtered);
}

function renderDesigns(designs) {
    const tbody = document.getElementById("designTableBody");
    const badge = document.getElementById("designCount");
    badge.textContent = designs.length + (designs.length === 1 ? " design" : " designs");

    if (!designs.length) {
        tbody.innerHTML = `
            <tr>
                <td colspan="7" class="empty-state">
                    <i class="bi bi-compass"></i>
                    No designs found. Use "Add New Design" to register an engineering drawing or revision.
                </td>
            </tr>
        `;
        return;
    }

    tbody.innerHTML = designs.map(d => `
        <tr>
            <td class="id-cell">DSN-${String(d.designId).padStart(3, "0")}</td>
            <td>
                <strong>${escapeHTML(d.designName)}</strong>
                ${d.version ? `<span class="version-badge">${escapeHTML(d.version)}</span>` : ""}
            </td>
            <td>
                <strong>${escapeHTML(d.projectName)}</strong>
                <span class="sub-text">${escapeHTML(d.clientName || "")}</span>
            </td>
            <td>
                <span class="file-ref">${escapeHTML(d.filePath || "-")}</span>
            </td>
            <td>
                <span>${escapeHTML(d.submittedByName || "-")}</span>
                <span class="sub-text">Reviewer: ${escapeHTML(d.reviewedByName || "Unassigned")}</span>
            </td>
            <td>
                <span class="${statusClass(d.status)}">${escapeHTML(d.status)}</span>
            </td>
            <td>
                <div class="action-group">
                    <button type="button" class="secondary-btn"
                            onclick="openDesignDetails(${Number(d.designId)})">
                        <i class="bi bi-eye"></i> View
                    </button>
                    <button type="button" class="secondary-btn"
                            onclick="openEditDesignModal(${Number(d.designId)})">
                        <i class="bi bi-pencil"></i> Edit
                    </button>
                    <button type="button" class="danger-btn"
                            onclick="deleteDesign(${Number(d.designId)})">
                        <i class="bi bi-trash"></i> Delete
                    </button>
                </div>
            </td>
        </tr>
    `).join("");
}

// ADD / EDIT MODAL
function openAddDesignModal() {
    editingDesignId = null;
    document.getElementById("designModalTitle").textContent = "Add New Design";
    document.getElementById("saveDesignBtn").textContent = "Save Design";
    document.getElementById("designForm").reset();
    document.getElementById("designVersion").value = "v1.0";
    document.getElementById("designStatus").value = "Draft";
    setFormMessage("");
    document.getElementById("designModal").classList.add("show");
}

function openEditDesignModal(designId) {
    const design = allDesigns.find(d => Number(d.designId) === Number(designId));
    if (!design) {
        showFeedback("Design record not found.", "error");
        return;
    }

    editingDesignId = design.designId;
    document.getElementById("designModalTitle").textContent = "Edit Design";
    document.getElementById("saveDesignBtn").textContent = "Update Design";

    document.getElementById("designProjectId").value = design.projectId || "";
    document.getElementById("designName").value = design.designName || "";
    document.getElementById("designVersion").value = design.version || "v1.0";
    document.getElementById("designStatus").value = design.status || "Draft";
    document.getElementById("designFilePath").value = design.filePath || "";
    document.getElementById("designSubmittedBy").value = design.submittedBy || "";
    document.getElementById("designReviewedBy").value = design.reviewedBy || "";
    document.getElementById("designDescription").value = design.description || "";

    setFormMessage("");
    document.getElementById("designModal").classList.add("show");
}

function closeDesignModal() {
    document.getElementById("designModal").classList.remove("show");
    editingDesignId = null;
}

// VIEW DETAILS MODAL
async function openDesignDetails(designId) {
    viewingDesignId = designId;
    const modal = document.getElementById("designDetailModal");
    const body = document.getElementById("designDetailBody");
    body.innerHTML = '<p class="empty-state">Loading design details...</p>';
    modal.classList.add("show");

    try {
        const response = await fetch("designs-data?id=" + encodeURIComponent(designId), {
            credentials: "same-origin"
        });
        if (handleUnauthorized(response)) return;

        const d = await response.json();
        if (!response.ok) {
            throw new Error(d.message || "Could not load design details.");
        }

        document.getElementById("designDetailTitle").textContent =
            d.designName + (d.version ? " (" + d.version + ")" : "");

        body.innerHTML = `
            <div class="detail-grid">
                <div class="detail-item">
                    <small>Design ID</small>
                    <strong>DSN-${String(d.designId).padStart(3, "0")}</strong>
                </div>
                <div class="detail-item">
                    <small>Approval Status</small>
                    <span class="${statusClass(d.status)}">${escapeHTML(d.status)}</span>
                </div>
                <div class="detail-item">
                    <small>Associated Project</small>
                    <strong>${escapeHTML(d.projectName)}</strong>
                </div>
                <div class="detail-item">
                    <small>Client &amp; Project Status</small>
                    <strong>${escapeHTML(d.clientName || "-")} (${escapeHTML(d.projectStatus || "-")})</strong>
                </div>
                <div class="detail-item">
                    <small>Version</small>
                    <strong>${escapeHTML(d.version || "v1.0")}</strong>
                </div>
                <div class="detail-item">
                    <small>Created At</small>
                    <strong>${escapeHTML(d.createdAt ? String(d.createdAt).split(".")[0] : "-")}</strong>
                </div>
                <div class="detail-item">
                    <small>Submitted By</small>
                    <strong>${escapeHTML(d.submittedByName || "-")}</strong>
                </div>
                <div class="detail-item">
                    <small>Reviewed By</small>
                    <strong>${escapeHTML(d.reviewedByName || "Not Assigned")}</strong>
                </div>
                <div class="detail-item full-width">
                    <small>File Path / Drawing Reference</small>
                    <p class="file-ref">${escapeHTML(d.filePath || "No file path specified")}</p>
                </div>
                <div class="detail-item full-width">
                    <small>Description &amp; Notes</small>
                    <p>${escapeHTML(d.description || "No description provided.")}</p>
                </div>
            </div>
        `;
    } catch (error) {
        body.innerHTML = `<p class="empty-state">${escapeHTML(error.message)}</p>`;
    }
}

function closeDesignDetailModal() {
    document.getElementById("designDetailModal").classList.remove("show");
    viewingDesignId = null;
}

document.getElementById("openAddDesignBtn").addEventListener("click", openAddDesignModal);
document.getElementById("closeDesignModalBtn").addEventListener("click", closeDesignModal);
document.getElementById("cancelDesignModalBtn").addEventListener("click", closeDesignModal);
document.getElementById("closeDesignDetailBtn").addEventListener("click", closeDesignDetailModal);
document.getElementById("closeDesignDetailFooterBtn").addEventListener("click", closeDesignDetailModal);

document.getElementById("editFromDesignDetailBtn").addEventListener("click", () => {
    const id = viewingDesignId;
    closeDesignDetailModal();
    if (id) openEditDesignModal(id);
});

document.getElementById("designModal").addEventListener("click", event => {
    if (event.target.id === "designModal") closeDesignModal();
});
document.getElementById("designDetailModal").addEventListener("click", event => {
    if (event.target.id === "designDetailModal") closeDesignDetailModal();
});

// SAVE DESIGN
document.getElementById("designForm").addEventListener("submit", async function (event) {
    event.preventDefault();

    const projectId = document.getElementById("designProjectId").value;
    const designName = document.getElementById("designName").value.trim();
    const version = document.getElementById("designVersion").value.trim() || "v1.0";
    const status = document.getElementById("designStatus").value;
    const filePath = document.getElementById("designFilePath").value.trim();
    const submittedBy = document.getElementById("designSubmittedBy").value;
    const reviewedBy = document.getElementById("designReviewedBy").value;
    const description = document.getElementById("designDescription").value.trim();

    if (!projectId || !designName) {
        setFormMessage("Please select a project and enter a design name.", "error");
        return;
    }

    const payload = {
        projectId: Number(projectId),
        designName,
        version,
        status,
        filePath,
        submittedBy: submittedBy ? Number(submittedBy) : "",
        reviewedBy: reviewedBy ? Number(reviewedBy) : "",
        description
    };
    if (editingDesignId) {
        payload.designId = editingDesignId;
    }

    const btn = document.getElementById("saveDesignBtn");
    btn.disabled = true;
    setFormMessage(editingDesignId ? "Updating design..." : "Saving design...");

    try {
        const response = await fetch("designs-data", {
            method: editingDesignId ? "PUT" : "POST",
            credentials: "same-origin",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify(payload)
        });
        if (handleUnauthorized(response)) return;

        const result = await response.json();
        if (!response.ok) {
            setFormMessage(result.message || "Could not save design.", "error");
            return;
        }

        closeDesignModal();
        showFeedback(result.message || "Design saved successfully.", "success");
        await loadDesigns();
    } catch (error) {
        console.error("Save design error:", error);
        setFormMessage("Network error while saving design.", "error");
    } finally {
        btn.disabled = false;
    }
});

// DELETE DESIGN
async function deleteDesign(designId) {
    const design = allDesigns.find(d => Number(d.designId) === Number(designId));
    if (!design) return;

    if (!confirm(`Are you sure you want to delete design "${design.designName}"?`)) {
        return;
    }

    try {
        const response = await fetch("designs-data?id=" + encodeURIComponent(designId), {
            method: "DELETE",
            credentials: "same-origin"
        });
        if (handleUnauthorized(response)) return;

        const result = await response.json();
        if (!response.ok) {
            showFeedback(result.message || "Could not delete design.", "error");
            return;
        }

        showFeedback(result.message || "Design deleted successfully.", "success");
        await loadDesigns();
    } catch (error) {
        console.error("Delete design error:", error);
        showFeedback("Unable to delete design.", "error");
    }
}

// SEARCH & FILTER LISTENERS
document.getElementById("designSearch").addEventListener("input", applyFilters);
document.getElementById("projectFilter").addEventListener("change", applyFilters);
document.getElementById("statusFilter").addEventListener("change", applyFilters);

document.getElementById("globalSearch").addEventListener("input", function () {
    document.getElementById("designSearch").value = this.value;
    applyFilters();
});

// INITIAL LOAD
Promise.all([loadCurrentProfile(), loadProjects(), loadStaff(), loadDesigns()]);
