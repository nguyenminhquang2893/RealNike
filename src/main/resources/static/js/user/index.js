document.addEventListener("DOMContentLoaded", function () {

    /* ===== ANIMATION CARD ===== */
    const products = document.querySelectorAll(".product-card-premium");

    if ("IntersectionObserver" in window) {
        const observer = new IntersectionObserver((entries, obs) => {
            entries.forEach(entry => {
                if (entry.isIntersecting) {
                    entry.target.style.opacity = "1";
                    entry.target.style.transform = "translateY(0)";
                    obs.unobserve(entry.target);
                }
            });
        }, { threshold: 0.1 });

        products.forEach(card => {
            card.style.opacity = "0";
            card.style.transform = "translateY(20px)";
            card.style.transition = "opacity 0.6s ease-out, transform 0.6s ease-out";
            observer.observe(card);
        });
    } else {
        products.forEach(card => {
            card.style.opacity = "1";
            card.style.transform = "translateY(0)";
        });
    }



    document.querySelectorAll(".filter-toggle").forEach(button => {
            button.addEventListener("click", function () {
                const dropdown = this.closest(".filter-dropdown");
                dropdown.classList.toggle("open");
            });
        });



});

/* RealNike home carousel: 5 seconds, controls, keyboard and pause on hover */
document.addEventListener('DOMContentLoaded', () => {
    const carousel = document.getElementById('rnHomeCarousel');
    if (!carousel) return;
    const slides = [...carousel.querySelectorAll('.rn-slide')];
    const dots = [...carousel.querySelectorAll('.rn-carousel-dot')];
    if (slides.length < 2) return;
    let current = 0;
    let timer = null;
    const delay = 5000;
    const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    const videos = slides.map(slide => slide.querySelector('video'));

    function show(index) {
        current = (index + slides.length) % slides.length;
        slides.forEach((slide, i) => {
            const active = i === current;
            slide.classList.toggle('is-active', active);
            slide.setAttribute('aria-hidden', String(!active));
            slide.inert = !active;
            if (videos[i]) {
                if (active) videos[i].play().catch(() => {});
                else videos[i].pause();
            }
        });
        dots.forEach((dot, i) => {
            dot.classList.toggle('is-active', i === current);
            dot.setAttribute('aria-current', String(i === current));
        });
    }
    function stop() { if (timer !== null) clearInterval(timer); timer = null; }
    function start() { stop(); if (!reducedMotion && !document.hidden) timer = setInterval(() => show(current + 1), delay); }
    function go(index) { show(index); start(); }
    carousel.querySelector('.rn-carousel-prev')?.addEventListener('click', () => go(current - 1));
    carousel.querySelector('.rn-carousel-next')?.addEventListener('click', () => go(current + 1));
    dots.forEach((dot, i) => dot.addEventListener('click', () => go(i)));
    carousel.addEventListener('mouseenter', stop);
    carousel.addEventListener('mouseleave', start);
    carousel.addEventListener('focusin', stop);
    carousel.addEventListener('focusout', e => { if (!carousel.contains(e.relatedTarget)) start(); });
    carousel.addEventListener('keydown', e => {
        if (e.key === 'ArrowLeft') { e.preventDefault(); go(current - 1); }
        if (e.key === 'ArrowRight') { e.preventDefault(); go(current + 1); }
    });
    document.addEventListener('visibilitychange', () => { if (document.hidden) stop(); else start(); });
    show(0);
    start();
});
