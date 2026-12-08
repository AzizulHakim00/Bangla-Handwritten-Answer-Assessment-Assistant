'use strict';

(() => {
  const dialog = document.querySelector('#workspace-assistant');
  const messages = dialog.querySelector('#assistant-messages');
  const form = dialog.querySelector('#assistant-form');
  const input = form.elements.question;
  const controls = [...dialog.querySelectorAll('[data-topic], button[type=submit]')];
  const pending = document.createElement('p');
  pending.className = 'assistant-message assistant-pending';
  pending.textContent = 'Checking…';
  let busy = false;
  let previousQuestion = '';

  document.addEventListener('click', event => {
    if (event.target.closest('.assistant-launch') && !dialog.open) {
      dialog.querySelector('[data-topic="practice"]').hidden = state.role !== 'TEACHER';
      dialog.showModal();
    }
  });
  dialog.querySelector('#assistant-close').addEventListener('click', () => dialog.close());
  dialog.addEventListener('close', () => document.querySelector('.assistant-launch')?.focus());

  function appendMessage(value, type, source, links = []) {
    const message = document.createElement('article');
    message.className = 'assistant-message ' + type;
    if (source) {
      const label = document.createElement('strong');
      label.textContent = source;
      message.append(label);
    }
    const text = document.createElement('p');
    text.textContent = value;
    message.append(text);
    if (links.length) {
      const actions = document.createElement('div');
      actions.className = 'assistant-links';
      for (const link of links) {
        const anchor = document.createElement('a');
        anchor.textContent = link.label;
        anchor.href = link.href;
        actions.append(anchor);
      }
      message.append(actions);
    }
    messages.append(message);
    if (messages.children.length > 30) messages.firstElementChild.remove();
    messages.scrollTop = messages.scrollHeight;
  }

  async function send(topic, label, question) {
    if (busy) return;
    busy = true;
    controls.forEach(button => { button.disabled = true; });
    appendMessage(label, 'assistant-user');
    pending.textContent = topic === 'practice' ? 'Generating the questions and student scripts…' : 'Working on it…';
    messages.append(pending);
    messages.scrollTop = messages.scrollHeight;
    const current = location.pathname === '/review' ? script() : null;
    try {
      const reply = await api('/assistant', {
        topic, question, previousQuestion: topic === 'ask' ? previousQuestion : undefined, scriptId: current?.id
      });
      pending.remove();
      const unavailable = reply.source === 'AI unavailable';
      appendMessage(reply.answer, unavailable ? 'assistant-error' : 'assistant-reply', reply.source, reply.links);
      if (question && !unavailable) previousQuestion = question;
      if (question && unavailable && !input.value) input.value = question;
    } catch (error) {
      pending.remove();
      appendMessage(error.message, 'assistant-error');
      if (question && !input.value) input.value = question;
    } finally {
      busy = false;
      controls.forEach(button => { button.disabled = false; });
    }
  }

  for (const button of dialog.querySelectorAll('[data-topic]')) {
    button.addEventListener('click', () => send(button.dataset.topic, button.textContent));
  }
  form.addEventListener('submit', event => {
    event.preventDefault();
    event.stopPropagation();
    const question = input.value.trim();
    if (!question || busy) return;
    input.value = '';
    send('ask', question, question);
  });
})();
