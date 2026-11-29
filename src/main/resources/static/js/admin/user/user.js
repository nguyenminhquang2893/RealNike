document.addEventListener('DOMContentLoaded', function() {
    
    // 1. Xác nhận Khóa / Mở khóa
    const statusForms = document.querySelectorAll('.form-status');
    statusForms.forEach(form => {
        form.addEventListener('submit', (e) => {
            const isLocking = form.querySelector('input[name="status"]').value === 'LOCKED';
            if (!confirm(`Bạn có chắc chắn muốn ${isLocking ? 'KHÓA' : 'MỞ KHÓA'} tài khoản này?`)) {
                e.preventDefault();
            }
        });
    });

    // 2. Xác nhận Xóa
    document.querySelectorAll('.form-delete').forEach(form => {
        form.addEventListener('submit', function(e) {
            e.preventDefault();
            const actionUrl = this.getAttribute('action').replace('/delete', '');

            if (confirm('CẢNH BÁO: Bạn có chắc chắn muốn XÓA VĨNH VIỄN tài khoản này?')) {
                fetch(actionUrl, {
                    method: 'DELETE',
                    headers: {
                        'X-CSRF-TOKEN': document.querySelector('meta[name="_csrf"]')?.content
                    }
                }).then(response => {
                    if (response.ok) {
                        window.location.reload();
                    } else {
                        alert("Lỗi khi xóa người dùng.");
                    }
                });
            }
        });
    });

    // 3. Logic Edit Modal

    const modal = document.getElementById('editUserModal');
    const editForm = document.getElementById('editForm');
    document.querySelectorAll(".edit-btn").forEach(btn => {
        btn.addEventListener("click", function () {

            const id = this.dataset.id;
            const fullName = this.dataset.fullname;
            const phone = this.dataset.phone;
            const role = this.dataset.role;
            const isUser = this.dataset.isUser === "true";

            const fullNameInput = document.getElementById("editFullName");
            const phoneInput = document.getElementById("editPhone");
            const roleInput = document.getElementById("editRole");

            fullNameInput.value = fullName;
            phoneInput.value = phone || "";
            roleInput.value = role;

            fullNameInput.readOnly = isUser;
            phoneInput.readOnly = isUser;

            editForm.action = `/admin/users/${id}/edit`;

            modal.style.display = "flex";
        });
    });

    //
    const closeBtns = document.querySelectorAll('.close-modal, .close-modal-btn');

    // Đóng modal
    closeBtns.forEach(btn => {
        btn.addEventListener('click', () => {
            modal.style.display = 'none';
        });
    });

    // Nhấn ngoài vùng modal để đóng
    window.addEventListener('click', (e) => {
        if (e.target === modal) {
            modal.style.display = 'none';
        }
    });
});