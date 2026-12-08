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

const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)');
const stageSelector = '[data-spatial-stage]';
let spatialDrag = null;

function selectSpatialStage(preview, index) {
  const stages = [...preview.querySelectorAll(stageSelector)];
  const stage = (index + stages.length) % stages.length;
  if (stage === Number(preview.dataset.stage)) return;
  preview.dataset.stage = stage;
  const details = preview.querySelectorAll('.spatial-detail');
  const labels = preview.querySelectorAll('.spatial-float');
  stages.forEach((button, position) => {
    button.setAttribute('aria-pressed', String(position === stage));
    details[position].hidden = position !== stage;
    labels[position].hidden = position !== stage;
  });
  preview.querySelector('[data-spatial-announcement]').textContent =
    stages[stage].textContent.trim() + '. ' + details[stage].querySelector('h3').textContent;
}

function setSpatialTilt(viewport, yaw, pitch) {
  viewport.style.setProperty('--yaw', yaw + 'deg');
  viewport.style.setProperty('--pitch', pitch + 'deg');
}

function resetSpatialTilt(viewport) {
  setSpatialTilt(viewport, 0, 0);
}

document.addEventListener('click', event => {
  const previewDialog = document.querySelector('#workflow-preview');
  if (event.target.closest('[data-preview-open]') && previewDialog && !previewDialog.open) previewDialog.showModal();
  if (event.target.closest('[data-preview-close]') || (previewDialog && event.target === previewDialog)) previewDialog?.close();
  const stage = event.target.closest(stageSelector);
  if (stage) {
    const preview = stage.closest('.spatial-preview');
    resetSpatialTilt(preview.querySelector('.spatial-viewport'));
    selectSpatialStage(preview, Number(stage.dataset.spatialStage));
  }
  const reset = event.target.closest('.spatial-reset');
  if (reset) resetSpatialTilt(reset.closest('.spatial-viewport'));
});

document.addEventListener('keydown', event => {
  if (!event.target.matches('.spatial-viewport')) return;
  const preview = event.target.closest('.spatial-preview');
  const stage = Number(preview.dataset.stage);
  const nextStage = {ArrowLeft: stage - 1, ArrowRight: stage + 1, Home: 0, End: 2}[event.key];
  if (nextStage === undefined) return;
  event.preventDefault();
  resetSpatialTilt(event.target);
  selectSpatialStage(preview, nextStage);
});

document.addEventListener('pointerdown', event => {
  const viewport = event.target.closest('.spatial-viewport');
  if (!viewport || event.target.closest('button') || spatialDrag || !event.isPrimary || event.button !== 0) return;
  spatialDrag = {
    viewport, id: event.pointerId, x: event.clientX, y: event.clientY,
    yaw: parseFloat(viewport.style.getPropertyValue('--yaw')) || 0,
    pitch: parseFloat(viewport.style.getPropertyValue('--pitch')) || 0,
    horizontal: false
  };
});

document.addEventListener('pointermove', event => {
  if (spatialDrag?.id !== event.pointerId) return;
  const {viewport, x, y, yaw, pitch} = spatialDrag;
  const dx = event.clientX - x;
  const dy = event.clientY - y;
  if (!spatialDrag.horizontal && Math.abs(dx) > 9 && Math.abs(dx) > Math.abs(dy)) {
    spatialDrag.horizontal = true;
    viewport.setPointerCapture(event.pointerId);
    viewport.classList.add('is-dragging');
  }
  if (spatialDrag.horizontal && !reducedMotion.matches) {
    setSpatialTilt(viewport, Math.max(-33, Math.min(33, yaw + dx / 3)), Math.max(-15, Math.min(15, pitch - dy / 3)));
  }
});

function finishSpatialDrag(event) {
  if (spatialDrag?.id !== event.pointerId) return;
  const {viewport, x, horizontal} = spatialDrag;
  spatialDrag = null;
  viewport.classList.remove('is-dragging');
  const dx = event.clientX - x;
  if (event.type === 'pointerup' && horizontal && Math.abs(dx) >= 54) {
    const preview = viewport.closest('.spatial-preview');
    selectSpatialStage(preview, Number(preview.dataset.stage) + (dx < 0 ? 1 : -1));
    resetSpatialTilt(viewport);
  } else if (event.type !== 'pointerup') {
    resetSpatialTilt(viewport);
  }
}

for (const type of ['pointerup', 'pointercancel', 'lostpointercapture']) {
  document.addEventListener(type, finishSpatialDrag);
}

if ('IntersectionObserver' in window && !reducedMotion.matches) {
  const observer = new IntersectionObserver(entries => {
    for (const {target, isIntersecting} of entries) {
      if (!isIntersecting) continue;
      target.classList.add('revealed');
      observer.unobserve(target);
    }
  }, {threshold: 0.15});
  const appRoot = document.querySelector('#app');
  const registerReveals = () => {
    appRoot.querySelectorAll('.page-enter [data-reveal]:not(.revealed)').forEach(element => observer.observe(element));
  };
  new MutationObserver(registerReveals).observe(appRoot, {childList: true});
  registerReveals();
}
