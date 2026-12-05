let allUsers = [];
let editingUserId = null;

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
    const el = document.getElementById("userFormMessage");
    el.textContent = message;
    el.className = type ? "form-message " + type : "form-message";
}

function roleBadgeClass(role) {
    if (role === "Admin") return "role-pill role-admin";
    if (role === "Manager") return "role-pill role-manager";
    return "role-pill";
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

// LOAD USERS
async function loadUsers() {
    const tbody = document.getElementById("userTableBody");
    try {
        const response = await fetch("users-data", { credentials: "same-origin" });
        if (handleUnauthorized(response)) return;

        const data = await response.json();
        if (!response.ok) {
            throw new Error(data.message || "Could not load users.");
        }

        allUsers = Array.isArray(data) ? data : [];
        syncCurrentUserProfile();
        updateStats();
        applyFilters();
    } catch (error) {
        console.error("User loading error:", error);
        tbody.innerHTML = `
            <tr>
                <td colspan="7" class="empty-state">
                    Unable to load users. Please refresh or check your session.
                </td>
            </tr>
        `;
    }
}

function syncCurrentUserProfile() {
    const me = allUsers.find(u => u.isCurrentUser);
    if (me) {
        document.getElementById("userName").textContent = me.fullName || "BuildSync User";
        document.getElementById("userRole").textContent = me.role || "User";
    }
}

function updateStats() {
    const total = allUsers.length;
    const active = allUsers.filter(u => u.status === "Active").length;
    const inactive = allUsers.filter(u => u.status === "Inactive").length;
    const admins = allUsers.filter(u => u.role === "Admin" && u.status === "Active").length;

    document.getElementById("statTotalUsers").textContent = total;
    document.getElementById("statActiveUsers").textContent = active;
    document.getElementById("statInactiveUsers").textContent = inactive;
    document.getElementById("statAdminUsers").textContent = admins;
}

function applyFilters() {
    const term = document.getElementById("userSearch").value.trim().toLowerCase();
    const roleFilter = document.getElementById("roleFilter").value;
    const statusFilter = document.getElementById("statusFilter").value;

    const filtered = allUsers.filter(user => {
        const matchesTerm = !term ||
            String(user.fullName || "").toLowerCase().includes(term) ||
            String(user.email || "").toLowerCase().includes(term) ||
            String(user.phone || "").toLowerCase().includes(term) ||
            String(user.role || "").toLowerCase().includes(term);

        const matchesRole = !roleFilter || user.role === roleFilter;
        const matchesStatus = !statusFilter || user.status === statusFilter;

        return matchesTerm && matchesRole && matchesStatus;
    });

    renderUsers(filtered);
}

function renderUsers(users) {
    const tbody = document.getElementById("userTableBody");
    const countBadge = document.getElementById("userCount");
    countBadge.textContent = users.length + (users.length === 1 ? " user" : " users");

    if (!users.length) {
        tbody.innerHTML = `
            <tr>
                <td colspan="7" class="empty-state">
                    <i class="bi bi-person-x"></i>
                    No users match the current filter criteria.
                </td>
            </tr>
        `;
        return;
    }

    tbody.innerHTML = users.map(user => {
        const isActive = user.status === "Active";
        const isSelf = Boolean(user.isCurrentUser);
        const toggleLabel = isActive ? "Deactivate" : "Activate";
        const toggleIcon = isActive ? "bi-person-dash" : "bi-person-check";
        const nextStatus = isActive ? "Inactive" : "Active";

        return `
            <tr>
                <td class="id-cell">USR-${String(user.userId).padStart(3, "0")}</td>
                <td>
                    <strong>${escapeHTML(user.fullName)}</strong>
                    ${isSelf ? '<span class="you-pill">You</span>' : ""}
                </td>
                <td>${escapeHTML(user.email)}</td>
                <td>
                    <span class="${roleBadgeClass(user.role)}">
                        ${escapeHTML(user.role)}
                    </span>
                </td>
                <td>${escapeHTML(user.phone || "-")}</td>
                <td>
                    <span class="status-pill ${isActive ? "status-active" : "status-inactive"}">
                        ${escapeHTML(user.status)}
                    </span>
                </td>
                <td>
                    <div class="action-group">
                        <button type="button" class="secondary-btn"
                                onclick="openEditUserModal(${Number(user.userId)})">
                            <i class="bi bi-pencil"></i> Edit
                        </button>
                        <button type="button" class="secondary-btn"
                                ${isSelf ? 'disabled title="You cannot deactivate your own logged-in account"' : ""}
                                onclick="toggleUserStatus(${Number(user.userId)}, '${nextStatus}')">
                            <i class="bi ${toggleIcon}"></i> ${toggleLabel}
                        </button>
                        <button type="button" class="danger-btn"
                                ${isSelf ? 'disabled title="You cannot delete your own logged-in account"' : ""}
                                onclick="deleteUser(${Number(user.userId)})">
                            <i class="bi bi-trash"></i> Delete
                        </button>
                    </div>
                </td>
            </tr>
        `;
    }).join("");
}

// MODAL HELPERS
function openAddUserModal() {
    editingUserId = null;
    document.getElementById("userModalTitle").textContent = "Add New User";
    document.getElementById("saveUserBtn").textContent = "Create User";
    document.getElementById("userForm").reset();
    document.getElementById("userStatusSelect").value = "Active";
    document.getElementById("userStatusSelect").disabled = false;

    const pwd = document.getElementById("userPassword");
    pwd.required = true;
    pwd.placeholder = "Minimum 6 characters";
    document.getElementById("userPasswordLabel").textContent = "Password *";
    document.getElementById("userPasswordHint").textContent =
        "Password must be at least 6 characters and is hashed with BCrypt.";

    setFormMessage("");
    document.getElementById("userModal").classList.add("show");
}

function openEditUserModal(userId) {
    const user = allUsers.find(u => Number(u.userId) === Number(userId));
    if (!user) {
        showFeedback("User record not found.", "error");
        return;
    }

    editingUserId = user.userId;
    document.getElementById("userModalTitle").textContent = "Edit User";
    document.getElementById("saveUserBtn").textContent = "Update User";

    document.getElementById("userFullName").value = user.fullName || "";
    document.getElementById("userEmail").value = user.email || "";
    document.getElementById("userPhone").value = user.phone || "";
    document.getElementById("userRoleSelect").value = user.role || "";
    document.getElementById("userStatusSelect").value = user.status || "Active";
    document.getElementById("userStatusSelect").disabled = Boolean(user.isCurrentUser);

    const pwd = document.getElementById("userPassword");
    pwd.value = "";
    pwd.required = false;
    pwd.placeholder = "Leave blank to keep current password";
    document.getElementById("userPasswordLabel").textContent = "New Password (Optional)";
    document.getElementById("userPasswordHint").textContent =
        "Leave blank to keep the existing password, or enter at least 6 characters to reset it.";

    setFormMessage("");
    document.getElementById("userModal").classList.add("show");
}

function closeUserModal() {
    document.getElementById("userModal").classList.remove("show");
    editingUserId = null;
}

document.getElementById("openAddUserBtn").addEventListener("click", openAddUserModal);
document.getElementById("closeUserModalBtn").addEventListener("click", closeUserModal);
document.getElementById("cancelUserModalBtn").addEventListener("click", closeUserModal);

document.getElementById("userModal").addEventListener("click", event => {
    if (event.target.id === "userModal") {
        closeUserModal();
    }
});

// CREATE / UPDATE USER
document.getElementById("userForm").addEventListener("submit", async function (event) {
    event.preventDefault();

    const fullName = document.getElementById("userFullName").value.trim();
    const email = document.getElementById("userEmail").value.trim();
    const phone = document.getElementById("userPhone").value.trim();
    const role = document.getElementById("userRoleSelect").value;
    const status = document.getElementById("userStatusSelect").value;
    const password = document.getElementById("userPassword").value;

    if (!fullName || !email || !role) {
        setFormMessage("Full name, email address, and role are required.", "error");
        return;
    }

    if (!editingUserId && password.length < 6) {
        setFormMessage("Password must be at least 6 characters long.", "error");
        return;
    }

    if (editingUserId && password.length > 0 && password.length < 6) {
        setFormMessage("New password must be at least 6 characters long.", "error");
        return;
    }

    const payload = {
        fullName,
        email,
        phone,
        role,
        status
    };

    if (editingUserId) {
        payload.userId = editingUserId;
    }
    if (password.length > 0) {
        payload.password = password;
    }

    const saveBtn = document.getElementById("saveUserBtn");
    saveBtn.disabled = true;
    setFormMessage(editingUserId ? "Updating user..." : "Creating user...");

    try {
        const response = await fetch("users-data", {
            method: editingUserId ? "PUT" : "POST",
            credentials: "same-origin",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify(payload)
        });
        if (handleUnauthorized(response)) return;

        const result = await response.json();
        if (!response.ok) {
            setFormMessage(result.message || "Could not save user.", "error");
            return;
        }

        closeUserModal();
        showFeedback(result.message || "User saved successfully.", "success");
        await loadUsers();
    } catch (error) {
        console.error("Save user error:", error);
        setFormMessage("Network error while saving user.", "error");
    } finally {
        saveBtn.disabled = false;
    }
});

// ACTIVATE / DEACTIVATE
async function toggleUserStatus(userId, nextStatus) {
    const user = allUsers.find(u => Number(u.userId) === Number(userId));
    if (!user) return;

    const actionWord = nextStatus === "Active" ? "activate" : "deactivate";
    if (!confirm(`Are you sure you want to ${actionWord} "${user.fullName}"?`)) {
        return;
    }

    try {
        const response = await fetch("users-data", {
            method: "PUT",
            credentials: "same-origin",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ userId: Number(userId), status: nextStatus })
        });
        if (handleUnauthorized(response)) return;

        const result = await response.json();
        if (!response.ok) {
            showFeedback(result.message || "Could not update user status.", "error");
            return;
        }

        showFeedback(result.message || "User status updated.", "success");
        await loadUsers();
    } catch (error) {
        console.error("Toggle status error:", error);
        showFeedback("Unable to update user status.", "error");
    }
}

// DELETE USER
async function deleteUser(userId) {
    const user = allUsers.find(u => Number(u.userId) === Number(userId));
    if (!user) return;

    if (!confirm(`Delete user "${user.fullName}" (${user.email})? This cannot be undone.`)) {
        return;
    }

    try {
        const response = await fetch("users-data?id=" + encodeURIComponent(userId), {
            method: "DELETE",
            credentials: "same-origin"
        });
        if (handleUnauthorized(response)) return;

        const result = await response.json();
        if (!response.ok) {
            showFeedback(result.message || "Could not delete user.", "error");
            return;
        }

        showFeedback(result.message || "User deleted successfully.", "success");
        await loadUsers();
    } catch (error) {
        console.error("Delete user error:", error);
        showFeedback("Unable to delete user.", "error");
    }
}

// SEARCH & FILTER LISTENERS
document.getElementById("userSearch").addEventListener("input", applyFilters);
document.getElementById("roleFilter").addEventListener("change", applyFilters);
document.getElementById("statusFilter").addEventListener("change", applyFilters);

document.getElementById("globalSearch").addEventListener("input", function () {
    document.getElementById("userSearch").value = this.value;
    applyFilters();
});

loadUsers();
