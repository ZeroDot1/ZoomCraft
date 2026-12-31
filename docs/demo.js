/* Local, synthetic preview of the app's filter modes. No camera or network access. */
import {demoFilters} from './demo-filters.js';
const sample = document.querySelector('#sample');
const size = document.querySelector('#size');
const palette = document.querySelector('#palette');
const description = document.querySelector('#filter-description');
const lang = document.documentElement.lang === 'de' ? 'de' : 'en';
const width = sample.width, height = sample.height;
const source = document.createElement('canvas');
source.width = width;
source.height = height;
const input = source.getContext('2d', {willReadFrequently: true});
const output = sample.getContext('2d');
const clamp = x => Math.max(0, Math.min(1, x));
function smooth(a, b, x) {
  const t = clamp((x - a) / (b - a));
  return t * t * (3 - 2 * t);
}

function drawLabel() {
  input.fillStyle = '#f7e9c8';
  input.fillRect(0, 0, width, height);
  input.fillStyle = '#263d33';
  input.fillRect(0, 0, width, 66);
  input.font = 'bold 30px system-ui, sans-serif';
  input.fillStyle = '#fff';
  input.fillText(lang === 'de' ? 'BEISPIEL · REGAL' : 'SAMPLE · SHELF', 30, 44);
  input.fillStyle = '#151515';
  input.font = 'bold 55px system-ui, sans-serif';
  input.fillText(lang === 'de' ? 'Haferflocken' : 'Oat flakes', 30, 135);
  input.font = '32px system-ui, sans-serif';
  input.fillText('500 g', 32, 184);
  input.font = 'bold 76px system-ui, sans-serif';
  input.fillText(lang === 'de' ? '1,79 €' : '€1.79', 30, 273);
  input.font = '26px system-ui, sans-serif';
  input.fillText(lang === 'de' ? 'Grundpreis 3,58 €/kg' : 'Unit price €3.58/kg', 32, 315);
  const colours = ['#d72c30', '#21823a', '#245dd5', '#f1c52a'];
  const labels = lang === 'de' ? ['Rot', 'Grün', 'Blau', 'Gelb'] : ['Red', 'Green', 'Blue', 'Yellow'];
  colours.forEach((colour, i) => {
    input.fillStyle = colour;
    input.fillRect(30 + i * 176, 352, 166, 78);
    input.fillStyle = i === 3 ? '#111' : '#fff';
    input.font = 'bold 24px system-ui, sans-serif';
    input.fillText(labels[i], 42 + i * 176, 400);
  });
}

function renderZoom() {
  const zoom = Number(size.value);
  sample.style.width = (zoom * 100) + '%';
  document.querySelector('output[for="size"]').value = zoom.toFixed(1).replace(/\.0$/, '') + '×';
}

let generation = 0;
async function yieldToBrowser() {
  if (globalThis.scheduler?.yield) await globalThis.scheduler.yield();
  else await new Promise(resolve => setTimeout(resolve, 0));
}

async function renderFilter(current) {
  output.drawImage(source, 0, 0);
  const mode = Number(palette.value);
  if (mode !== 0) {
    const frame = output.getImageData(0, 0, width, height);
    const pixels = frame.data;
    const original = new Uint8ClampedArray(pixels);
    function channel(x, y, c) {
      x = Math.max(0, Math.min(width - 1, x));
      y = Math.max(0, Math.min(height - 1, y));
      return original[(y * width + x) * 4 + c] / 255;
    }
    for (let y = 0; y < height; y++) {
      if (y > 0 && y % 16 === 0) {
        await yieldToBrowser();
        if (current !== generation) return;
      }
      for (let x = 0; x < width; x++) {
      const i = (y * width + x) * 4;
      const r = original[i]/255, g = original[i+1]/255, b = original[i+2]/255;
      const l = .299*r + .587*g + .114*b;
      const threshold = n => smooth(n/255-.018, n/255+.018, l);
      let c = [r,g,b], v, chroma = Math.max(r,g,b)-Math.min(r,g,b);
      switch (mode) {
        case 1: c = [1-r,1-g,1-b]; break;
        case 2: v=threshold(115); c=[v,v,0]; break;
        case 3: v=threshold(115); c=[1-v,1-v,0]; break;
        case 4: v=threshold(115); c=[v,v,1-v]; break;
        case 5: v=threshold(115); c=[v,26/255*(1-v)+v,153/255*(1-v)]; break;
        case 6: c=[0,threshold(100),0]; break;
        case 7: v=threshold(100); c=[v,v*32/255,v*32/255]; break;
        case 8: v=threshold(120); c=[v,v,v]; break;
        case 9: c=[clamp(r*1.15+10/255),g*.85,b*.2]; break;
        case 11: c=[l,l,l]; break;
        case 13: v=1-threshold(120); c=[v,v,v]; break;
        case 14: v=1-smooth(.36,.62,l); c=[0,v,v]; break;
        case 15: v=smooth(.38,.6,l); c=[1*(1-v)+.01*v,.78*(1-v)+.03*v,.24*(1-v)+.15*v]; break;
        case 16: c=c.map((n,k) => {
          const avg=(channel(x-1,y,k)+channel(x+1,y,k)+channel(x,y-1,k)+channel(x,y+1,k))/4;
          return clamp(n+Math.max(-.15,Math.min(.15,(n-avg)*1.5)));
        }); break;
        case 17: v=1-smooth(.15,.85,l); c=[v,v,v]; break;
        case 18: v=1-smooth(.35,.65,l); c=[.729*v,v,0]; break;
        case 19: case 20: {
          v=smooth(-.3,.3,r-g-(mode===20?.2*chroma:0));
          const t=smooth(.02,.2,chroma), f=.25+.75*l;
          c=[v*f,.65*(1-v)*f+.72*v*f,(1-v)*f].map(n=>l*(1-t)+n*t);
          break;
        }
        case 21: {
          v=smooth(-.35,.35,b-.5*(r+g));
          const t=smooth(.02,.2,chroma), f=.25+.75*l;
          c=[1*(1-v)+.15*v,.3*(1-v)+v,.25*(1-v)+.55*v].map(n=>l*(1-t)+n*f*t);
          break;
        }
        case 10: case 12: {
          let mag=0;
          for(let k=0;k<3;k++){
            const gx=(channel(x+1,y-1,k)+2*channel(x+1,y,k)+channel(x+1,y+1,k)-channel(x-1,y-1,k)-2*channel(x-1,y,k)-channel(x-1,y+1,k))*.25;
            const gy=(channel(x-1,y+1,k)+2*channel(x,y+1,k)+channel(x+1,y+1,k)-channel(x-1,y-1,k)-2*channel(x,y-1,k)-channel(x+1,y-1,k))*.25;
            mag+=gx*gx+gy*gy;
          }
          v=smooth(.06,.22,Math.sqrt(mag/3));
          c=mode===10?[v,v,v]:[r*.32*(1-v),g*.32*(1-v)+v,b*.32*(1-v)+.35*v];
          break;
        }
      }
      pixels[i]=255*clamp(c[0]); pixels[i+1]=255*clamp(c[1]); pixels[i+2]=255*clamp(c[2]);
      }
    }
    if (current !== generation) return;
    output.putImageData(frame, 0, 0);
  }
}
let frame;
function selectFilter() {
  const current = ++generation;
  description.textContent = demoFilters[Number(palette.value)].description[lang];
  if (frame != null) cancelAnimationFrame(frame);
  frame = requestAnimationFrame(async () => {
    frame = undefined;
    await renderFilter(current);
  });
}
demoFilters.forEach((filter, index) => {
  palette.add(new Option(filter[lang], String(index), index === 0, index === 0));
});
palette.remove(0); // Replace the static no-script fallback with the complete list.
palette.value = '0';
size.addEventListener('input', async () => renderZoom());
palette.addEventListener('change', async () => selectFilter());
drawLabel();
renderZoom();
selectFilter();
