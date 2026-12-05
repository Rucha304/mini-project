(function syncTopbarProfile() {
    const nameEl = document.getElementById("userName");
    const roleEl = document.getElementById("userRole");
    if (!nameEl && !roleEl) {
        return;
    }

    fetch("users-data?me=true", { credentials: "same-origin" })
        .then(res => {
            if (res.status === 401) {
                window.location.href = "index.html";
                return null;
            }
            return res.ok ? res.json() : null;
        })
        .then(me => {
            if (!me) {
                return;
            }
            if (nameEl) {
                nameEl.textContent = me.fullName || "BuildSync User";
            }
            if (roleEl) {
                roleEl.textContent = me.role || "User";
            }
        })
        .catch(() => {
            // Non-critical topbar sync
        });
})();
