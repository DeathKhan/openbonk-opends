const scenes = [
  {id:'run',name:'Map',caption:'Follow your route without covering the fight.',top:'A Forest run on the upper display',bottom:'The live Forest map with discovered landmarks and enemies'},
  {id:'route',name:'Route',caption:'Plan up to six stops as you explore.',top:'A fight continues in the Forest',bottom:'Route planner with controls for stops and markers'},
  {id:'upgrade',name:'Upgrades',caption:'Compare three offers below while your gear and stats stay above.',top:'Fox in Forest with inventory on the left and stats on the right',bottom:'Silver Tome, Firestaff and Golden Tome with their stat changes'},
  {id:'panel',name:'Panel',preview:true,caption:'Adjust zoom, orientation and performance.',top:'Forest backdrop while settings are open',bottom:'Panel settings with Quality, heading up and automatic boss zoom selected'},
  {id:'stage',name:'Stage',caption:'Choose a map and tier on top. Read its description and records below.',top:'Stage controls on the left and Fox on the right',bottom:'Forest description and tier records on the lower screen'},
  {id:'title',name:'Menus',caption:'Keep the logo above and the menu controls below.',top:'The centered Megabonk logo and tagline over the Forest',bottom:'The title menu with Builds, Leaderboard and History'}
];
const list = document.querySelector('.tour');
const pair = [...document.querySelectorAll('.stack .screen')];
const caption = document.querySelector('#caption');
const credit = document.querySelector('#screens .credit');
const deviceCredit = credit.textContent;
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
    image.src = 'shots/'+scene.id+'-'+side+'.png';
    return image;
  });
  Promise.all(images.map(img=>img.decode())).then(() => {
    if (ticket !== requested) return;
    images.forEach((img,i) => { pair[i].href=img.src; pair[i].replaceChildren(img); });
    for (const b of list.children) b.setAttribute('aria-pressed',String(b.dataset.scene===scene.id));
    caption.textContent=scene.caption;
    credit.textContent=scene.preview ? 'OpenDS desktop preview with an Android lower screen.' : deviceCredit;
  }).catch(() => {
    if(ticket===requested) caption.textContent='Couldn’t load both screens. Select a scene to try again.';
  });
}
for (const scene of scenes) {
  const button = document.createElement('button');
  button.type='button';
  button.dataset.scene=scene.id;
  button.setAttribute('aria-pressed',String(scene.id==='run'));
  const image=new Image();
  image.src='shots/'+scene.id+'-bottom.png';
  image.alt='';
  button.append(image,scene.name);
  button.addEventListener('click',()=>show(scene));
  button.addEventListener('keydown', event => {
    const next = {ArrowRight:1,ArrowDown:1,ArrowLeft:-1,ArrowUp:-1}[event.key];
    if(!next) return;
    event.preventDefault();
    const other = list.children[(scenes.indexOf(scene)+next+scenes.length)%scenes.length];
    other.focus();
    other.click();
  });
  list.append(button);
}
list.hidden=false;
const zoom=document.querySelector('.enlarge');
zoom.hidden=false;
zoom.addEventListener('click',()=>enlarge(pair[1]));
document.querySelectorAll('.screen, .panel-shots a').forEach(link=>link.addEventListener('click',event=>{
  if(event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
  event.preventDefault();
  enlarge(link);
}));
viewer.addEventListener('click',event=>{ if(event.target!==photo) viewer.close(); });
viewer.addEventListener('close',()=>photo.removeAttribute('src'));
