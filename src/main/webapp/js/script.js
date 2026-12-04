// PASSWORD SHOW / HIDE FUNCTIONALITY

const passwordInput = document.getElementById("password");
const togglePassword = document.getElementById("togglePassword");

togglePassword.addEventListener("click", function () {

    // Check current password field type
    const isPassword = passwordInput.type === "password";

    // Toggle password visibility
    passwordInput.type = isPassword ? "text" : "password";

    // Change eye icon
    this.innerHTML = isPassword
        ? '<i class="bi bi-eye-slash"></i>'
        : '<i class="bi bi-eye"></i>';

});