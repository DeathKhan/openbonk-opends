const scenes = [
  {id:'run',name:'Map',caption:'Live map, compass, and route controls below while combat stays clear up top.',top:'Forest run on the upper screen',bottom:'Live Forest map with landmarks and enemies'},
  {id:'route',name:'Route',caption:'Plan up to six waypoints as you explore.',top:'Forest combat on the upper screen',bottom:'Route planner on the lower screen'},
  {id:'upgrade',name:'Upgrades',caption:'Compare offers below while inventory and stats stay visible up top.',top:'Inventory and stats on the upper screen',bottom:'Upgrade offers with stat comparisons on the lower screen'},
  {id:'character',name:'Character',caption:'Pick heroes, skins, and hats up top while weapon, passive, and records follow below.',top:'Character select on the upper screen',bottom:'Character weapon, passive, and records on the lower screen'},
  {id:'stage',name:'Stage',caption:'Pick map, tier, and challenge up top with stage info and records below.',top:'Stage select on the upper screen',bottom:'Stage description and records on the lower screen'},
  {id:'alpha12-pause',name:'Pause',caption:'Inventory and stats stay visible up top while pause actions open below.',top:'Paused game with inventory and stats on the upper screen',bottom:'Pause menu on the lower screen'},
  {id:'title',name:'Menus',caption:'Title logo stays up top while quest progress and menus open below.',top:'Megabonk title over Forest',bottom:'Quest progress and menu controls on the lower screen'}
];
const list = document.querySelector('.tour');
const pair = [...document.querySelectorAll('.stack .screen')];
const caption = document.querySelector('#caption');
const viewer = document.querySelector('dialog');
const photo = viewer.querySelector('img');
let requested = 0;

function enlarge(link) {
  if (!viewer.showModal) { location.href = link.href; return; }
  photo.src = link.href;
  photo.alt = link.querySelector('img')?.alt || link.textContent.trim();
  viewer.showModal();
}

function show(scene) {
  const ticket = ++requested;
  const images = ['top','bottom'].map(side => {
    const image = new Image();
    image.alt = scene[side];
    image.src = 'shots/' + scene.id + '-' + side + '.png';
    return image;
  });
  Promise.all(images.map(img => img.decode())).then(() => {
    if (ticket !== requested) return;
    images.forEach((img, i) => { pair[i].href = img.src; pair[i].replaceChildren(img); });
    for (const b of list.children) b.setAttribute('aria-pressed', String(b.dataset.scene === scene.id));
    caption.textContent = scene.caption;
  }).catch(() => {
    if (ticket === requested) caption.textContent = 'Could not load screenshot.';
  });
}

for (const scene of scenes) {
  const button = document.createElement('button');
  button.type = 'button';
  button.dataset.scene = scene.id;
  button.setAttribute('aria-pressed', String(scene.id === 'run'));
  button.textContent = scene.name;
  button.addEventListener('click', () => {
    show(scene);
    button.scrollIntoView({behavior:'smooth',inline:'center',block:'nearest'});
  });
  list.append(button);
}
list.hidden = false;

const zoom = document.querySelector('.enlarge');
if (zoom) {
  zoom.hidden = false;
  zoom.addEventListener('click', () => enlarge(pair[1]));
}

document.querySelectorAll('.screen').forEach(link => link.addEventListener('click', event => {
  if (event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
  event.preventDefault();
  enlarge(link);
}));
viewer.addEventListener('click', event => { if (event.target !== photo) viewer.close(); });
viewer.addEventListener('close', () => photo.removeAttribute('src'));
