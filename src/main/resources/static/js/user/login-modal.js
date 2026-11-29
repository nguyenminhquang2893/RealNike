document.addEventListener('DOMContentLoaded', () => {
  const menu = document.querySelector('.site-header .has-mega');
  const toggle = menu?.querySelector('.rn-category-toggle');
  const modal = document.getElementById('rn-login-modal');
  const dialog = modal?.querySelector('.rn-login-dialog');
  const loginTrigger = document.querySelector('.rn-login-open');
  let previousFocus = null;

  function closeMenu() {
    menu?.classList.remove('rn-open');
    toggle?.setAttribute('aria-expanded', 'false');
  }
  toggle?.addEventListener('click', event => {
    event.preventDefault();
    const isOpen = menu.classList.toggle('rn-open');
    toggle.setAttribute('aria-expanded', String(isOpen));
  });
  document.addEventListener('click', event => {
    if (menu && !menu.contains(event.target)) closeMenu();
  });

  function openModal(event) {
    if (!modal) return; // Allow normal /login navigation if markup is missing.
    event.preventDefault();
    closeMenu();
    previousFocus = document.activeElement;
    modal.classList.add('rn-visible');
    modal.setAttribute('aria-hidden', 'false');
    document.body.classList.add('rn-modal-locked');
    modal.querySelector('#rn-login-email')?.focus();
  }
  function closeModal() {
    if (!modal) return;
    modal.classList.remove('rn-visible');
    modal.setAttribute('aria-hidden', 'true');
    document.body.classList.remove('rn-modal-locked');
    previousFocus?.focus?.();
  }
  loginTrigger?.addEventListener('click', openModal);
  modal?.querySelector('.rn-login-close')?.addEventListener('click', closeModal);
  modal?.querySelector('.rn-login-backdrop')?.addEventListener('click', closeModal);
  document.addEventListener('keydown', event => {
    if (event.key === 'Escape') { closeModal(); closeMenu(); }
    if (event.key !== 'Tab' || !modal?.classList.contains('rn-visible')) return;
    const focusables = [...dialog.querySelectorAll('a[href],button:not([disabled]),input:not([disabled])')];
    if (!focusables.length) return;
    const first = focusables[0], last = focusables[focusables.length - 1];
    if (event.shiftKey && document.activeElement === first) { event.preventDefault(); last.focus(); }
    else if (!event.shiftKey && document.activeElement === last) { event.preventDefault(); first.focus(); }
  });
  const password = modal?.querySelector('#rn-login-password');
  const passwordToggle = modal?.querySelector('.rn-password-toggle');
  passwordToggle?.addEventListener('click', () => {
    const show = password.type === 'password';
    password.type = show ? 'text' : 'password';
    passwordToggle.textContent = show ? 'Ẩn' : 'Hiện';
    passwordToggle.setAttribute('aria-pressed', String(show));
    passwordToggle.setAttribute('aria-label', show ? 'Ẩn mật khẩu' : 'Hiện mật khẩu');
  });
});
