// PASSWORD SHOW / HIDE FUNCTIONALITY

const passwordInput = document.getElementById("password");
const togglePassword = document.getElementById("togglePassword");

if (togglePassword && passwordInput) {
    togglePassword.addEventListener("click", function () {
        const isPassword = passwordInput.type === "password";
        passwordInput.type = isPassword ? "text" : "password";
        this.innerHTML = isPassword
            ? '<i class="bi bi-eye-slash"></i>'
            : '<i class="bi bi-eye"></i>';
    });
}

// LOGIN ERROR FEEDBACK FROM QUERY STRING (?error=invalid or ?error=inactive)
(function showLoginErrorFromQuery() {
    const formMessage = document.getElementById("formMessage");
    if (!formMessage) {
        return;
    }

    const params = new URLSearchParams(window.location.search);
    const errorCode = params.get("error");

    const messages = {
        invalid: "Invalid email or password. Please check your credentials and try again.",
        inactive: "Your account has been deactivated. Please contact an administrator."
    };

    if (errorCode && messages[errorCode]) {
        formMessage.setAttribute("role", "alert");
        formMessage.style.color = "#c93434";
        formMessage.style.background = "#ffeaea";
        formMessage.style.border = "1px solid #f5c2c2";
        formMessage.style.borderRadius = "8px";
        formMessage.style.padding = "10px 12px";
        formMessage.style.marginTop = "12px";
        formMessage.style.fontWeight = "500";
        formMessage.textContent = messages[errorCode];
    }
})();
