// PONG — Mobile App Logic + Animated Rig State Machine
const $=s=>document.querySelector(s), $$=s=>[...document.querySelectorAll(s)];

function pongSVG(state='idle', mini=false){
  const id=Math.random().toString(36).slice(2,7);
  return `<svg class="pong-rig ${state} ${mini?'mini':''}" viewBox="0 0 200 260" xmlns="http://www.w3.org/2000/svg" role="img" aria-label="Pong robot">
  <defs><linearGradient id="g${id}" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#ffffff"/><stop offset="100%" stop-color="#e0f2fe"/></linearGradient><filter id="glow${id}"><feGaussianBlur stdDeviation="2.5" result="b"/><feMerge><feMergeNode in="b"/><feMergeNode in="SourceGraphic"/></feMerge></filter></defs>
  <g class="bob">
    <!-- antennas -->
    <g class="antenna" style="transform-origin:75px 32px"><line x1="75" y1="32" x2="62" y2="8" stroke="#94a3b8" stroke-width="3" stroke-linecap="round"/><circle class="antenna-light" cx="62" cy="8" r="6" fill="#22d3ee" filter="url(#glow${id})"/></g>
    <g class="antenna" style="transform-origin:125px 32px"><line x1="125" y1="32" x2="138" y2="8" stroke="#94a3b8" stroke-width="3" stroke-linecap="round"/><circle class="antenna-light" cx="138" cy="8" r="6" fill="#22d3ee" filter="url(#glow${id})"/></g>
    <circle class="ripple" cx="62" cy="8" r="10" fill="none" stroke="#22d3ee" stroke-width="2"/>
    <circle class="ripple ripple2" cx="138" cy="8" r="10" fill="none" stroke="#22d3ee" stroke-width="2"/>
    <!-- legs -->
    <g class="legs-group"><rect x="78" y="172" width="14" height="34" rx="7" fill="url(#g${id})" stroke="#cbd5e1"/><rect x="108" y="172" width="14" height="34" rx="7" fill="url(#g${id})" stroke="#cbd5e1"/><ellipse cx="85" cy="210" rx="12" ry="6" fill="#0f172a"/><ellipse cx="115" cy="210" rx="12" ry="6" fill="#0f172a"/><circle cx="85" cy="222" r="3" fill="#22d3ee" opacity=".7"/><circle cx="115" cy="222" r="3" fill="#22d3ee" opacity=".7"/></g>
    <!-- torso -->
    <g class="torso-group"><rect x="62" y="108" width="76" height="68" rx="18" fill="url(#g${id})" stroke="#cbd5e1" stroke-width="1.5"/><circle class="core" cx="100" cy="138" r="16" fill="#082f49" stroke="#22d3ee" stroke-width="2.5" filter="url(#glow${id})"/><path d="M100 146 C92 138 90 132 95 129 C98 127 100 130 100 132 C100 130 102 127 105 129 C110 132 108 138 100 146Z" fill="#22d3ee"/><rect x="78" y="158" width="44" height="5" rx="2.5" fill="#e2e8f0"/></g>
    <!-- arms -->
    <g class="arm-l"><path d="M62 120 Q42 128 38 150" stroke="#e2e8f0" stroke-width="12" stroke-linecap="round" fill="none"/><circle cx="38" cy="154" r="9" fill="#fff" stroke="#cbd5e1"/></g>
    <g class="arm-r"><path d="M138 120 Q158 128 162 150" stroke="#e2e8f0" stroke-width="12" stroke-linecap="round" fill="none"/><circle cx="162" cy="154" r="9" fill="#fff" stroke="#cbd5e1"/></g>
    <!-- head -->
    <g class="head-group"><rect x="52" y="28" width="96" height="78" rx="22" fill="url(#g${id})" stroke="#cbd5e1" stroke-width="1.5"/><rect x="62" y="42" width="76" height="46" rx="14" fill="#0f172a"/>
      <g class="eye blink"><path d="M72 62 Q80 54 88 62" stroke="#22d3ee" stroke-width="3.5" fill="none" stroke-linecap="round"/></g>
      <g class="eye blink"><path d="M112 62 Q120 54 128 62" stroke="#22d3ee" stroke-width="3.5" fill="none" stroke-linecap="round"/></g>
      <g class="mouth"><rect class="eq-bar" x="88" y="76" width="4" height="6" rx="2" fill="#22d3ee"/><rect class="eq-bar" x="95" y="74" width="4" height="8" rx="2" fill="#22d3ee" style="animation-delay:.15s"/><rect class="eq-bar" x="102" y="76" width="4" height="6" rx="2" fill="#22d3ee" style="animation-delay:.3s"/><rect class="eq-bar" x="109" y="74" width="4" height="8" rx="2" fill="#22d3ee" style="animation-delay:.45s"/></g>
      <circle cx="100" cy="98" r="3" fill="#22d3ee" opacity=".8"/>
    </g>
  </g></svg>`;
}
let globalState='idle', globalMini=false;
function renderPong(el,state=globalState,mini=globalMini){ if(el) el.innerHTML=pongSVG(state,mini); }
function renderAllPongs(){ $$('[data-pong]').forEach(el=>renderPong(el, el.dataset.pongState||globalState, el.dataset.pongMini==='1'||globalMini)); 
  // named mounts
  const mounts={brandPong:'brandPong',topPong:'topPong',welcomePong:'welcomePong',dashPong:'dashPong',hudPong:'hudPong',contextPong:'contextPong',voicePong:'voicePong',globalPong:'globalPong'};
  Object.values(mounts).forEach(id=>{const e=document.getElementById(id); if(e) renderPong(e, globalState, globalMini);});
}
function setAllPong(state){ globalState=state; renderAllPongs(); $$('#stateRow button').forEach(b=>b.classList.toggle('active',b.dataset.state===state)); }
function setMini(mini){ globalMini=mini; renderAllPongs(); $('#rigModeLabel').textContent=mini?'Mini-Head':'Full-Body'; }

// Navigation
const titles={welcome:['Welcome & Onboarding','Meet Pong, your fully animated floating AI companion.'],dashboard:['Main Dashboard','Pong is Active & Hovering • Connected to Gemini'],hud:['Floating HUD & Resize','Drag corners • Morph Full-Body ↔ Mini-Head below 96dp'],context:['Context-Aware Detection','Pong sees your screen and acts in context.'],rules:['Rule Builder & Automation','WHEN trigger → THEN Gemini Agent Mode'],engine:['Gemini Agent Engine','Model, memory, reasoning & voice settings.'],privacy:['Privacy & Permissions','Local sanitization before transmission.'],workflows:['Workflow Automation','Multi-step routines with live toggles.'],voice:['Voice Chat','Talk to Pong live — full-body speaking animation.']};
function go(name){ $$('.screen').forEach(s=>s.classList.remove('active')); const el=$('#screen-'+name); if(el) el.classList.add('active'); $$('#mainNav button').forEach(b=>b.classList.toggle('active',b.dataset.screen===name)); $$('#bottomNav button').forEach(b=>b.classList.toggle('active',b.dataset.screen===name)); if(titles[name]){$('#screenTitle').textContent=titles[name][0];$('#screenSub').textContent=titles[name][1];} const sc=$('.scroll'); if(sc) sc.scrollTop=0; if(name==='voice') setAllPong('speaking'); if(name==='context') setAllPong('scanning'); if(name==='welcome') setAllPong('waving'); closeSheet(); }
function openSheet(){ $('#sheetBackdrop').classList.add('show'); $('#moreSheet').classList.add('show'); }
function closeSheet(){ $('#sheetBackdrop').classList.remove('show'); $('#moreSheet').classList.remove('show'); }
$('#mainNav')?.addEventListener('click',e=>{const b=e.target.closest('button'); if(b && b.dataset.screen){ go(b.dataset.screen); closeSheet(); }});
$('#bottomNav')?.addEventListener('click',e=>{const b=e.target.closest('button'); if(!b)return; if(b.dataset.screen==='more'){ openSheet(); } else { go(b.dataset.screen); }});
$('#stateRow')?.addEventListener('click',e=>{const b=e.target.closest('button'); if(b) setAllPong(b.dataset.state);});
$('#globalSize')?.addEventListener('input',e=>{const v=+e.target.value; $('#rigSizeLabel').textContent=v+' dp'; setMini(v<96);});

// Carousel
const slides=[['👋','Waves, thinks & works','Every limb is alive — antennas twitch when listening, hands gesture while speaking, chest core pulses while reasoning.'],['⬚','Floating HUD that morphs','Shrink below 96dp and Pong tucks into a Mini-Head orb. Expand and the full body pops back to point & gesture.'],['🛡️','Private by design','On-device regex + NLP sanitizer redacts cards, SSNs, OTPs & passwords before Gemini ever sees them.']];
let slideIdx=0;
function showSlide(){ const [icon,t,p]=slides[slideIdx]; $('#carouselSlide').innerHTML=`<div class="slide-icon">${icon}</div><h3>${t}</h3><p>${p}</p>`; $('#carouselDots').textContent=slides.map((_,i)=>i===slideIdx?'●':'○').join(' '); }
function nextSlide(){ slideIdx=(slideIdx+1)%slides.length; showSlide(); }
function prevSlide(){ slideIdx=(slideIdx-1+slides.length)%slides.length; showSlide(); }

// HUD resize / drag
const hudBox=$('#hudBox'), hudStage=$('#hudStage');
let hudW=200,hudH=240;
function updateHUD(){ hudBox.style.width=hudW+'px'; hudBox.style.height=hudH+'px'; $('#hudSizeVal').textContent=`${hudW} × ${hudH}`; const dp=hudW; const mini=dp<96||$('#dockToggle').checked; setMini(mini); $('#lodLabel').textContent=mini?'MINI-HEAD':'FULL-BODY'; $('#lodFill').style.width=Math.min(100,Math.max(12,dp/3))+'%'; $('#lodHint').textContent=mini?'Only head + antennas • visor eyes active':'Torso, arms & legs visible'; $('#hudPong').style.width=mini?'68px':'104px'; }
$('#hudSize')?.addEventListener('input',e=>{hudW=+e.target.value; hudH=Math.round(hudW*1.18); updateHUD();});
$('#transparency')?.addEventListener('input',e=>{ $('#transVal').textContent=e.target.value+'%'; hudBox.style.opacity=e.target.value/100; });
$('#dockToggle')?.addEventListener('change',e=>{ hudBox.classList.toggle('docked',e.target.checked); updateHUD(); });
$('#resizeHandle')?.addEventListener('pointerdown',e=>{ e.preventDefault(); const sx=e.clientX,sy=e.clientY,sw=hudW,sh=hudH; const move=ev=>{ hudW=Math.max(60,Math.min(340,sw+(ev.clientX-sx))); hudH=Math.max(80,Math.min(380,sh+(ev.clientY-sy))); $('#hudSize').value=hudW; updateHUD(); }; const up=()=>{removeEventListener('pointermove',move);removeEventListener('pointerup',up);}; addEventListener('pointermove',move); addEventListener('pointerup',up); });
hudBox?.addEventListener('pointerdown',e=>{ if(e.target.closest('.resize-handle')||e.target.closest('button'))return; const sx=e.clientX,sy=e.clientY,ox=hudBox.offsetLeft,oy=hudBox.offsetTop; const move=ev=>{ hudBox.style.left=Math.max(0,Math.min(260,ox+ev.clientX-sx))+'px'; hudBox.style.top=Math.max(0,Math.min(220,oy+ev.clientY-sy))+'px'; }; const up=()=>{removeEventListener('pointermove',move);removeEventListener('pointerup',up);}; addEventListener('pointermove',move); addEventListener('pointerup',up); });
hudBox?.addEventListener('click',e=>{ if(globalMini){ setAllPong('waving'); setTimeout(()=>setAllPong('idle'),1200); $('#hudChatText').textContent='Mini-Head tapped! Full-body preview popped up 👋'; }});
function toggleHudRing(){ $('#hudRing').classList.toggle('show'); }
function hudAction(a){ const msgs={mic:'🎙️ Listening… speak now!',ocr:'◎ OCR Lens scanning screen text… Found: "Nike Runner $129"',settings:'⚙️ Opening Agent Engine settings…',min:'– Minimized to Mini-Head orb'}; $('#hudChatText').textContent=msgs[a]||a; if(a==='min'){hudW=70;hudH=90;updateHUD();} if(a==='ocr') setAllPong('scanning'); if(a==='mic') setAllPong('listening'); setTimeout(()=>setAllPong('idle'),1800); }
$('#hudToggleBtn')?.addEventListener('click',()=>{ const h=$('#globalHud'); h.classList.toggle('hidden'); $('#hudToggleBtn').textContent=h.classList.contains('hidden')?'○ HUD OFF':'◉ HUD ON'; });
$('#dashHudToggle')?.addEventListener('change',e=>{ $('#globalHud').classList.toggle('hidden',!e.target.checked); });
function toggleGlobalHud(){ $('#globalHud').classList.add('hidden'); }

// Context
function setContextMode(mini){ setMini(mini); $('#ctxFullBtn').classList.toggle('active',!mini); $('#ctxMiniBtn').classList.toggle('active',mini); $('#lens').style.display=mini?'none':'grid'; setAllPong(mini?'scanning':'scanning'); }
function contextAsk(q){ if(!q) return; setAllPong('thinking'); $('#contextReply').textContent='Pong is thinking…'; setTimeout(()=>{ setAllPong('speaking'); $('#contextReply').textContent=`Pong: For "${q}" — I analyzed the Nike Runner page: $129, 4.8★ (2.3k reviews), free shipping. Cheapest alternative $112. Want me to compare or find coupons?`; setTimeout(()=>setAllPong('idle'),2200); },900); }

// Rules
let rules=[{t:'Maps',a:'Navigation Agent',d:'Extract addresses, transit times & routes.',on:true},{t:'Gmail / Slack',a:'Communication Agent',d:'Suggest quick drafts, summarize threads.',on:true},{t:'Screenshot',a:'Multi-modal OCR Lens',d:'Extract text, parse data from any screen.',on:true},{t:'Clipboard',a:'Action Bridge',d:'Translate, format, add to tasks instantly.',on:false}];
function renderRules(){ $('#rulesGrid').innerHTML=rules.map((r,i)=>`<div class="rule-card"><div style="display:flex;justify-content:space-between"><span class="trigger">WHEN ${r.t}</span><label><input type="checkbox" ${r.on?'checked':''} onchange="toggleRule(${i})"><span class="switch"></span></label></div><div class="arrow">↓ THEN ↓</div><div class="agent">✦ ${r.a}</div><p class="desc">${r.d}</p></div>`).join(''); }
function toggleRule(i){ rules[i].on=!rules[i].on; renderRules(); }
function addRule(){ $('#addRuleForm').style.display='block'; }
function saveRule(){ rules.push({t:$('#newTrigger').value,a:$('#newAgent').value,d:'Custom rule — runs on-device first.',on:true}); renderRules(); $('#addRuleForm').style.display='none'; }

// Engine
$('#modelSwitch')?.addEventListener('click',e=>{ const b=e.target.closest('button'); if(!b)return; $$('#modelSwitch button').forEach(x=>x.classList.remove('active')); b.classList.add('active'); $('#topModel').textContent=b.dataset.model; });
$('#depth')?.addEventListener('input',e=>{ $('#depthVal').textContent=['Low','Balanced','High'][+e.target.value]; });
function testVoice(){ const txt='Hi, I\'m Pong! Your floating AI companion, ready to help.'; $('#voiceOut').textContent='🔊 '+txt; try{ const u=new SpeechSynthesisUtterance(txt); u.rate=1; speechSynthesis.speak(u);}catch(e){} setAllPong('speaking'); setTimeout(()=>setAllPong('idle'),2000); }

// Privacy sanitizer
function sanitize(text){ return text.replace(/\b\d{4}[\s-]?\d{4}[\s-]?\d{4}[\s-]?\d{4}\b/g,'<mark>[CARD]</mark>').replace(/\b\d{3}-\d{2}-\d{4}\b/g,'<mark>[SSN]</mark>').replace(/\b\d{6}\b/g,'<mark>[OTP]</mark>').replace(/password\s*[:=]\s*\S+/gi,'<mark>[PASSWORD]</mark>').replace(/[\w.]+@[\w.]+/g,'<mark>[EMAIL]</mark>').replace(/secret\d+/gi,'<mark>[SECRET]</mark>'); }
function updateSanitize(){ $('#sanitizeOut').innerHTML=sanitize($('#sanitizeInput').value); }
$('#sanitizeInput')?.addEventListener('input',updateSanitize);
function addKeyword(){ const k=prompt('Keyword to blacklist:'); if(k){ const s=document.createElement('span'); s.textContent=k; $('#blacklist').insertBefore(s,$('#blacklist button')); } }

// Workflows
const workflows=[{n:'Morning Briefing',s:['Read news','Summarize','Sync to Calendar'],on:true},{n:'Receipt to Expense',s:['Scan receipt','Extract total','Write to Sheets'],on:true},{n:'Research & Save',s:['Extract article','Summarize','Push to Notion'],on:false}];
function renderWorkflows(){ $('#workflowsGrid').innerHTML=workflows.map((w,i)=>`<div class="workflow-card"><div style="display:flex;justify-content:space-between"><h4>${w.n}</h4><label><input type="checkbox" ${w.on?'checked':''} onchange="workflows[${i}].on=this.checked"><span class="switch"></span></label></div><div class="flow-steps">${w.s.map((s,j)=>`${j?'<i>→</i>':''}<span>${s}</span>`).join('')}</div><small style="color:var(--muted)">Trigger: ${i===0?'7:00 AM daily':i===1?'On screenshot':'On share'}</small></div>`).join(''); }
function runWorkflow(){ const name=$('#runSelect').value; const w=workflows.find(x=>x.n===name); const box=$('#workflowProgress'); box.innerHTML=''; setAllPong('thinking'); w.s.forEach((s,i)=>{ setTimeout(()=>{ const d=document.createElement('div'); d.className='done'; d.innerHTML=`<span>${i+1}. ${s}</span><b>✓ Done</b>`; box.appendChild(d); if(i===w.s.length-1){ setAllPong('success'); setTimeout(()=>setAllPong('idle'),1500);} },600*(i+1)); }); }

// Voice
let listening=false;
function toggleVoice(){ listening=!listening; $('#micMain').textContent=listening?'⏹️':'🎙️'; $('#soundwave').classList.toggle('playing',listening); $('#voiceStatus').textContent=listening?'🎧 Listening… speak now':'Tap mic to talk to Pong'; setAllPong(listening?'listening':'idle'); if(listening){ setTimeout(()=>{ if(listening){ listening=false; $('#micMain').textContent='🎙️'; $('#soundwave').classList.remove('playing'); $('#voiceStatus').textContent='Tap mic to talk to Pong'; addMsg('user','What are the key items on my screen?'); setAllPong('thinking'); setTimeout(()=>{ setAllPong('speaking'); $('#soundwave').classList.add('playing'); addMsg('pong','I see you\'re browsing flights to Tokyo! Compare prices or check calendar?'); setTimeout(()=>{$('#soundwave').classList.remove('playing'); setAllPong('idle');},2400); },900);} },2600);} }
function addMsg(who,text){ const d=document.createElement('div'); d.className='msg '+who; d.textContent=text; $('#chatLog').appendChild(d); $('#chatLog').scrollTop=9999; }
function sendVoice(){ const v=$('#voiceInput').value.trim(); if(!v)return; addMsg('user',v); $('#voiceInput').value=''; setAllPong('thinking'); setTimeout(()=>{ setAllPong('speaking'); $('#soundwave').classList.add('playing'); addMsg('pong',`Got it — "${v}". I checked your screen context and I'm on it! ✦`); setTimeout(()=>{$('#soundwave').classList.remove('playing'); setAllPong('idle');},2000); },800); }
function quickReply(t){ addMsg('user',t); setAllPong('thinking'); setTimeout(()=>{ setAllPong('speaking'); addMsg('pong',`On it! ${t} — pulling live results for you now. ✦`); setTimeout(()=>setAllPong('idle'),1800); },700); }
function voiceAction(a){ $('#voiceStatus').textContent=a==='mute'?'🔇 Muted':a==='keyboard'?'⌨️ Keyboard open':'🔊 Speaker on'; }

// Counters animation
function animateCount(el,target){ let n=0; const step=Math.ceil(target/40); const t=setInterval(()=>{ n+=step; if(n>=target){n=target;clearInterval(t);} el.textContent=n.toLocaleString(); },30); }

// Init
renderAllPongs(); renderRules(); renderWorkflows(); updateSanitize(); updateHUD(); showSlide(); setInterval(nextSlide,6000);
animateCount($('#statScanned'),1284); animateCount($('#statWorkflows'),342); animateCount($('#statInteractions'),8941);
setAllPong('waving'); setTimeout(()=>setAllPong('idle'),2200);
// Global HUD drag
(()=>{ const h=$('#globalHud'); h.addEventListener('pointerdown',e=>{ if(e.target.closest('button'))return; const sx=e.clientX,sy=e.clientY,ox=h.offsetLeft,oy=h.offsetTop; const mv=ev=>{ h.style.left=Math.max(0,ev.clientX-sx+ox)+'px'; h.style.top=Math.max(0,ev.clientY-sy+oy)+'px'; h.style.right='auto'; h.style.bottom='auto'; }; const up=()=>{removeEventListener('pointermove',mv);removeEventListener('pointerup',up);}; addEventListener('pointermove',mv); addEventListener('pointerup',up); }); })();
// Live status bar clock
function tickClock(){ const d=new Date(); let h=d.getHours(),m=d.getMinutes(); const ap=h>=12?'PM':'AM'; h=h%12||12; $('#sbTime').textContent=`${h}:${String(m).padStart(2,'0')}`; }
tickClock(); setInterval(tickClock,15000);
// PWA install prompt
let deferredPrompt; addEventListener('beforeinstallprompt',e=>{ e.preventDefault(); deferredPrompt=e; const b=document.createElement('button'); b.textContent='＋ Install Pong'; b.className='btn-primary'; b.style.cssText='position:fixed;top:8px;left:50%;transform:translateX(-50%);z-index:80;font-size:12px;padding:8px 14px'; b.onclick=()=>{ deferredPrompt.prompt(); }; document.querySelector('.phone')?.appendChild(b); setTimeout(()=>b.remove(),9000); });
