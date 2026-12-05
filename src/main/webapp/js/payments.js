(function () {
    "use strict";

    let payments = [];
    let invoices = [];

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

    function statusClassName(status) {
        return "status-" + String(status || "Draft").toLowerCase().replace(/\s+/g, "-");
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
        document.getElementById("pageFeedbackText").textContent = message;
        banner.className = "feedback-banner show " + type;
    }

    function hideFeedback() {
        document.getElementById("pageFeedback").className = "feedback-banner";
    }

    function setFormMessage(type, message) {
        const el = document.getElementById("paymentFormMessage");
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
        const totalPayments = payments.length;
        const totalReceived = payments.reduce((sum, p) => sum + Number(p.amount || 0), 0);

        const unpaidInvoices = invoices.filter(inv => {
            if (inv.status === "Cancelled" || inv.status === "Paid") return false;
            return Math.max(0, Number(inv.totalAmount || 0) - Number(inv.paidAmount || 0)) > 0;
        });

        const totalOutstanding = unpaidInvoices.reduce((sum, inv) =>
            sum + Math.max(0, Number(inv.totalAmount || 0) - Number(inv.paidAmount || 0)), 0);

        document.getElementById("statTotalPayments").textContent = totalPayments;
        document.getElementById("statTotalReceived").textContent = formatCurrency(totalReceived);
        document.getElementById("statPendingInvoices").textContent = unpaidInvoices.length;
        document.getElementById("statOutstandingBalance").textContent = formatCurrency(totalOutstanding);
    }

    function populateInvoiceSelect() {
        const select = document.getElementById("invoiceSelect");
        select.innerHTML = '<option value="">Select unpaid invoice</option>';

        const payable = invoices.filter(inv => {
            if (inv.status === "Cancelled" || inv.status === "Paid") return false;
            return Math.max(0, Number(inv.totalAmount || 0) - Number(inv.paidAmount || 0)) > 0;
        });

        if (!payable.length) {
            const opt = document.createElement("option");
            opt.value = "";
            opt.textContent = "No unpaid invoices available";
            opt.disabled = true;
            select.appendChild(opt);
            return;
        }

        payable.forEach(inv => {
            const balance = Math.max(0, Number(inv.totalAmount || 0) - Number(inv.paidAmount || 0));
            const opt = document.createElement("option");
            opt.value = inv.invoiceId;
            opt.textContent = `${inv.invoiceNumber} — ${inv.projectName} (${inv.clientName}) — Balance: ${formatCurrency(balance)}`;
            select.appendChild(opt);
        });
    }

    function updateInvoicePreview() {
        const invoiceId = Number(document.getElementById("invoiceSelect").value);
        const box = document.getElementById("invoicePreviewBox");
        const amountInput = document.getElementById("paymentAmount");

        const inv = invoices.find(i => Number(i.invoiceId) === invoiceId);
        if (!inv) {
            box.classList.remove("show");
            amountInput.removeAttribute("max");
            return;
        }

        const total = Number(inv.totalAmount || 0);
        const paid = Number(inv.paidAmount || 0);
        const balance = Math.max(0, total - paid);

        document.getElementById("previewTotal").textContent = formatCurrency(total);
        document.getElementById("previewPaid").textContent = formatCurrency(paid);
        document.getElementById("previewBalance").textContent = formatCurrency(balance);
        amountInput.max = balance.toFixed(2);
        box.classList.add("show");
    }

    function renderPayments() {
        const search = document.getElementById("paymentSearch").value.trim().toLowerCase();
        const method = document.getElementById("methodFilter").value;
        const fromDate = document.getElementById("fromDateFilter").value;
        const toDate = document.getElementById("toDateFilter").value;

        const filtered = payments.filter(pay => {
            const matchesSearch = !search ||
                String(pay.paymentId).includes(search) ||
                String(pay.invoiceNumber || "").toLowerCase().includes(search) ||
                String(pay.projectName || "").toLowerCase().includes(search) ||
                String(pay.clientName || "").toLowerCase().includes(search) ||
                String(pay.transactionReference || "").toLowerCase().includes(search) ||
                String(pay.notes || "").toLowerCase().includes(search);

            const matchesMethod = !method || pay.paymentMethod === method;
            const matchesFrom = !fromDate || (pay.paymentDate && pay.paymentDate >= fromDate);
            const matchesTo = !toDate || (pay.paymentDate && pay.paymentDate <= toDate);

            return matchesSearch && matchesMethod && matchesFrom && matchesTo;
        });

        document.getElementById("paymentCount").textContent =
            filtered.length + (filtered.length === 1 ? " payment" : " payments");

        const tbody = document.getElementById("paymentTableBody");

        if (!filtered.length) {
            tbody.innerHTML = `
                <tr>
                    <td colspan="10" class="empty-state">
                        <i class="bi bi-currency-exchange"></i>
                        No payments found. Use "Record Payment" to log a client payment.
                    </td>
                </tr>`;
            return;
        }

        tbody.innerHTML = filtered.map(pay => {
            const id = Number(pay.paymentId);
            const stClass = statusClassName(pay.invoiceStatus);
            return `
                <tr>
                    <td class="id-cell">#${id}</td>
                    <td>${escapeHTML(pay.paymentDate || "—")}</td>
                    <td><strong>${escapeHTML(pay.invoiceNumber)}</strong></td>
                    <td>
                        <strong>${escapeHTML(pay.projectName)}</strong>
                        <div style="font-size:11px; color:#65758b;">${escapeHTML(pay.clientName)}</div>
                    </td>
                    <td><span class="method-badge">${escapeHTML(pay.paymentMethod)}</span></td>
                    <td>${escapeHTML(pay.transactionReference || "—")}</td>
                    <td><strong style="color:#188754;">${formatCurrency(pay.amount)}</strong></td>
                    <td>${formatCurrency(pay.invoiceBalance)}</td>
                    <td><span class="status ${stClass}">${escapeHTML(pay.invoiceStatus)}</span></td>
                    <td>
                        <div class="action-group">
                            <button type="button" class="secondary-btn" data-action="view" data-id="${id}">
                                <i class="bi bi-eye"></i> View
                            </button>
                            <button type="button" class="danger-btn" data-action="delete" data-id="${id}">
                                <i class="bi bi-arrow-counterclockwise"></i> Reverse
                            </button>
                        </div>
                    </td>
                </tr>`;
        }).join("");
    }

    async function loadData() {
        const tbody = document.getElementById("paymentTableBody");
        tbody.innerHTML = `<tr><td colspan="10" class="empty-state">Loading payments...</td></tr>`;

        try {
            const [payRes, invRes] = await Promise.all([
                fetch("payments-data", { credentials: "same-origin" }),
                fetch("invoices-data", { credentials: "same-origin" })
            ]);

            if (handleAuthRedirect(payRes) || handleAuthRedirect(invRes)) return;

            const [payData, invData] = await Promise.all([
                parseJsonSafe(payRes),
                parseJsonSafe(invRes)
            ]);

            if (!payRes.ok) throw new Error(payData.message || "Could not load payments.");
            if (!invRes.ok) throw new Error(invData.message || "Could not load invoices.");

            payments = Array.isArray(payData) ? payData : [];
            invoices = Array.isArray(invData) ? invData : [];

            updateSummaryCards();
            populateInvoiceSelect();
            renderPayments();
        } catch (error) {
            tbody.innerHTML = `
                <tr>
                    <td colspan="10" class="empty-state">
                        <i class="bi bi-exclamation-triangle"></i>
                        ${escapeHTML(error.message || "Failed to load payment records.")}
                    </td>
                </tr>`;
            showFeedback("error", error.message || "Failed to load payment records.");
        }
    }

    async function openPaymentDetails(paymentId) {
        const body = document.getElementById("paymentDetailBody");
        body.innerHTML = `<p class="empty-state">Loading payment details...</p>`;
        openModal("paymentDetailModal");

        try {
            const response = await fetch("payments-data?id=" + encodeURIComponent(paymentId), {
                credentials: "same-origin"
            });
            if (handleAuthRedirect(response)) return;

            const pay = await parseJsonSafe(response);
            if (!response.ok) throw new Error(pay.message || "Could not load payment details.");

            document.getElementById("paymentDetailTitle").textContent =
                "Payment #" + Number(pay.paymentId) + " — " + pay.invoiceNumber;

            const stClass = statusClassName(pay.invoiceStatus);
            body.innerHTML = `
                <div class="detail-grid">
                    <div class="detail-item">
                        <small>Payment Amount</small>
                        <strong style="color:#188754; font-size:16px;">${formatCurrency(pay.amount)}</strong>
                    </div>
                    <div class="detail-item">
                        <small>Payment Date</small>
                        <strong>${escapeHTML(pay.paymentDate || "—")}</strong>
                    </div>
                    <div class="detail-item">
                        <small>Invoice</small>
                        <strong>${escapeHTML(pay.invoiceNumber)}</strong>
                    </div>
                    <div class="detail-item">
                        <small>Invoice Status</small>
                        <span class="status ${stClass}">${escapeHTML(pay.invoiceStatus)}</span>
                    </div>
                    <div class="detail-item">
                        <small>Project</small>
                        <strong>${escapeHTML(pay.projectName)}</strong>
                    </div>
                    <div class="detail-item">
                        <small>Client</small>
                        <strong>${escapeHTML(pay.clientName)}</strong>
                    </div>
                    <div class="detail-item">
                        <small>Payment Method</small>
                        <strong>${escapeHTML(pay.paymentMethod)}</strong>
                    </div>
                    <div class="detail-item">
                        <small>Transaction Reference</small>
                        <strong>${escapeHTML(pay.transactionReference || "Not provided")}</strong>
                    </div>
                    <div class="detail-item">
                        <small>Invoice Total / Paid</small>
                        <strong>${formatCurrency(pay.invoiceTotal)} / ${formatCurrency(pay.invoicePaid)}</strong>
                    </div>
                    <div class="detail-item">
                        <small>Remaining Balance</small>
                        <strong>${formatCurrency(pay.invoiceBalance)}</strong>
                    </div>
                    <div class="detail-item">
                        <small>Recorded By</small>
                        <strong>${escapeHTML(pay.recordedByName || "System")}</strong>
                    </div>
                    <div class="detail-item">
                        <small>Recorded At</small>
                        <strong>${escapeHTML(pay.createdAt || "—")}</strong>
                    </div>
                    <div class="detail-item full-width">
                        <small>Notes</small>
                        <p>${escapeHTML(pay.notes || "No notes provided.")}</p>
                    </div>
                </div>`;
        } catch (error) {
            body.innerHTML = `<p class="empty-state">${escapeHTML(error.message)}</p>`;
        }
    }

    async function reversePayment(paymentId) {
        if (!confirm(`Reverse payment #${paymentId}? This will remove the payment record and restore the invoice balance.`)) {
            return;
        }

        try {
            const response = await fetch("payments-data?id=" + encodeURIComponent(paymentId), {
                method: "DELETE",
                credentials: "same-origin"
            });
            if (handleAuthRedirect(response)) return;

            const result = await parseJsonSafe(response);
            if (!response.ok) throw new Error(result.message || "Could not reverse payment.");

            showFeedback("success", result.message || "Payment reversed successfully.");
            await loadData();
        } catch (error) {
            showFeedback("error", error.message || "Could not reverse payment.");
        }
    }

    async function handlePaymentSubmit(event) {
        event.preventDefault();
        setFormMessage("", "Recording payment...");

        const invoiceId = Number(document.getElementById("invoiceSelect").value);
        const paymentDate = document.getElementById("paymentDate").value;
        const amount = Number(document.getElementById("paymentAmount").value);
        const paymentMethod = document.getElementById("paymentMethod").value;
        const transactionReference = document.getElementById("transactionReference").value.trim();
        const notes = document.getElementById("paymentNotes").value.trim();

        if (!invoiceId || invoiceId <= 0) {
            setFormMessage("error", "Please select an invoice.");
            return;
        }
        if (!paymentDate) {
            setFormMessage("error", "Payment date is required.");
            return;
        }
        if (!Number.isFinite(amount) || amount <= 0) {
            setFormMessage("error", "Payment amount must be greater than zero.");
            return;
        }

        const inv = invoices.find(i => Number(i.invoiceId) === invoiceId);
        if (inv) {
            const balance = Math.max(0, Number(inv.totalAmount || 0) - Number(inv.paidAmount || 0));
            if (amount > balance + 0.0001) {
                setFormMessage("error", "Payment amount exceeds the outstanding balance of " + formatCurrency(balance) + ".");
                return;
            }
        }

        try {
            const response = await fetch("payments-data", {
                method: "POST",
                credentials: "same-origin",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({
                    invoiceId,
                    paymentDate,
                    amount,
                    paymentMethod,
                    transactionReference,
                    notes
                })
            });
            if (handleAuthRedirect(response)) return;

            const result = await parseJsonSafe(response);
            if (!response.ok) {
                throw new Error(result.message || "Could not record payment.");
            }

            closeModal("recordPaymentModal");
            showFeedback(
                "success",
                `Payment recorded! Invoice status is now "${result.invoiceStatus}" (Remaining: ${formatCurrency(result.remainingBalance)}).`
            );
            await loadData();
        } catch (error) {
            setFormMessage("error", error.message || "Could not record payment.");
        }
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
        document.getElementById("closeFeedbackBtn").addEventListener("click", hideFeedback);

        document.getElementById("paymentSearch").addEventListener("input", renderPayments);
        document.getElementById("methodFilter").addEventListener("change", renderPayments);
        document.getElementById("fromDateFilter").addEventListener("change", renderPayments);
        document.getElementById("toDateFilter").addEventListener("change", renderPayments);
        document.getElementById("globalSearch").addEventListener("input", function () {
            document.getElementById("paymentSearch").value = this.value;
            renderPayments();
        });
        document.getElementById("resetFiltersBtn").addEventListener("click", () => {
            document.getElementById("paymentSearch").value = "";
            document.getElementById("globalSearch").value = "";
            document.getElementById("methodFilter").value = "";
            document.getElementById("fromDateFilter").value = "";
            document.getElementById("toDateFilter").value = "";
            renderPayments();
        });

        document.getElementById("openRecordPaymentBtn").addEventListener("click", () => {
            document.getElementById("paymentForm").reset();
            document.getElementById("paymentDate").value = new Date().toISOString().split("T")[0];
            document.getElementById("invoicePreviewBox").classList.remove("show");
            setFormMessage("", "");
            populateInvoiceSelect();
            openModal("recordPaymentModal");
        });
        document.getElementById("invoiceSelect").addEventListener("change", updateInvoicePreview);
        document.getElementById("closePaymentModalBtn").addEventListener("click", () => closeModal("recordPaymentModal"));
        document.getElementById("cancelPaymentModalBtn").addEventListener("click", () => closeModal("recordPaymentModal"));

        document.getElementById("closePaymentDetailBtn").addEventListener("click", () => closeModal("paymentDetailModal"));
        document.getElementById("closePaymentDetailFooterBtn").addEventListener("click", () => closeModal("paymentDetailModal"));

        ["recordPaymentModal", "paymentDetailModal"].forEach(modalId => {
            document.getElementById(modalId).addEventListener("click", function (event) {
                if (event.target === this) closeModal(modalId);
            });
        });

        document.getElementById("paymentTableBody").addEventListener("click", function (event) {
            const btn = event.target.closest("button[data-action]");
            if (!btn) return;
            const action = btn.getAttribute("data-action");
            const id = Number(btn.getAttribute("data-id"));
            if (action === "view") {
                openPaymentDetails(id);
            } else if (action === "delete") {
                reversePayment(id);
            }
        });

        document.getElementById("paymentForm").addEventListener("submit", handlePaymentSubmit);

        loadData();
    });
})();
