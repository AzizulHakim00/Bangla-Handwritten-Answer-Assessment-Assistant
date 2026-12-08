'use strict';
const message = document.querySelector('#dataset-message');
const sampleCards = document.querySelector('#dataset-samples');
const template = document.querySelector('#dataset-card');

async function loadDataset() {
  const response = await fetch('/samples/dataset.json');
  if (!response.ok) throw new Error('Dataset unavailable');
  const {samples} = await response.json();
  for (const sample of samples) {
    const card = template.content.cloneNode(true);
    card.querySelector('.sample-id').textContent = sample.id + ' · ' + sample.subject;
    card.querySelector('h3').textContent = sample.topic;
    card.querySelector('.sample-question').textContent = sample.question;
    card.querySelector('.sample-transcription').textContent = sample.transcription;
    card.querySelector('.sample-image-link').href = sample.image;
    const image = card.querySelector('img');
    image.src = sample.image;
    image.alt = 'Synthetic Bangla answer sheet about ' + sample.topic;
    card.querySelector('.sample-download').href = sample.image;
    for (const criterion of sample.rubric) {
      const row = document.createElement('li');
      row.textContent = criterion.text + ' · ' + criterion.marks + ' marks';
      card.querySelector('ul').append(row);
    }
    sampleCards.append(card);
  }
  const count = document.querySelector('#dataset-count');
  count.textContent = samples.length + (samples.length === 1 ? ' sheet' : ' sheets');
  count.hidden = false;
  message.hidden = true;
}

loadDataset().catch(() => {
  message.textContent = 'The sample previews could not load. Try opening the dataset JSON.';
});
