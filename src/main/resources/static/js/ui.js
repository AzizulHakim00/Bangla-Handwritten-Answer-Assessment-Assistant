'use strict';
// Feedback stays independent of the assessment state and its background refreshes.
document.addEventListener('click', event => {
  const button = event.target.closest('.button');
  if (!button || button.disabled || window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;
  const bounds = button.getBoundingClientRect();
  const ripple = document.createElement('span');
  ripple.className = 'ui-ripple';
  ripple.setAttribute('aria-hidden', 'true');
  ripple.style.setProperty('--ripple-x', (event.detail ? event.clientX - bounds.left : bounds.width / 2) + 'px');
  ripple.style.setProperty('--ripple-y', (event.detail ? event.clientY - bounds.top : bounds.height / 2) + 'px');
  button.append(ripple);
  ripple.addEventListener('animationend', () => ripple.remove(), {once: true});
  // A preference change can suppress animationend while feedback is present.
  setTimeout(() => ripple.remove(), 750);
});

// Highlight the upload destination only while a file is over it.
for (const type of ['dragenter', 'dragover']) {
  document.addEventListener(type, event => {
    const dropzone = event.target.closest('#dropzone');
    if (dropzone) dropzone.classList.add('drag-active');
  });
}
for (const type of ['dragleave', 'drop']) {
  document.addEventListener(type, event => {
    const dropzone = event.target.closest('#dropzone');
    if (dropzone && (type === 'drop' || !dropzone.contains(event.relatedTarget))) {
      dropzone.classList.remove('drag-active');
    }
  });
}
