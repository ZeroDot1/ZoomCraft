const sample = document.querySelector('#sample');
const size = document.querySelector('#size');
const palette = document.querySelector('#palette');
function updateSample() {
  sample.style.fontSize = size.value + 'rem';
  document.querySelector('output').value = size.value + '×';
  const [ink, paper] = palette.value.split('/');
  sample.style.color = ink;
  sample.style.backgroundColor = paper;
}
size.oninput = palette.onchange = updateSample;
updateSample();
