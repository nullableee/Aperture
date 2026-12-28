let selected=null,port=null,interval=null,pending=false;

function sampleMedia() {
 const metadata=navigator.mediaSession?.metadata;
 if (!metadata?.title?.trim()) return null;
 const eligible=Array.from(document.querySelectorAll("audio,video")).filter(m=>!m.ended&&m.readyState>0);
 const media=eligible.find(m=>!m.paused)||eligible.find(m=>m.currentTime>0);
 if (!media) return null;
 const allowed=/^https:\/\/(?:i\.scdn\.co\/image\/[a-fA-F0-9]{20,128}|i1\.sndcdn\.com\/[A-Za-z0-9._-]{1,240}\.(?:jpg|jpeg|png))$/i;
 const art=(metadata.artwork||[]).map(a=>a.src).find(url=>typeof url==="string"&&allowed.test(url))||"";
 const time=x=>Number.isFinite(x)?Math.max(0,Math.min(x,604800)):0;
 return {
  title:metadata.title.slice(0,256),
  artist:(metadata.artist||"").slice(0,256),
  album:(metadata.album||"").slice(0,256),
  art,
  duration:time(media.duration),
  position:time(media.currentTime),
  playing:!media.paused
 };
}

function stop() {
 const tab=selected;
 const connection=port;
 selected=null;
 port=null;
 if (interval!==null) clearInterval(interval);
 interval=null;
 if (connection) {
  try { connection.disconnect(); } catch (_) {}
 }
 if (tab!==null) chrome.action.setBadgeText({tabId:tab,text:""}).catch(()=>{});
}

async function update() {
 if (pending||port===null||selected===null) return;
 const tab=selected,connection=port;
 pending=true;
 try {
  const values=await chrome.scripting.executeScript({target:{tabId:tab},world:"MAIN",func:sampleMedia});
  if (selected!==tab||port!==connection) return;
  connection.postMessage({media:values[0]?.result||null});
 } catch (_) {
  if (selected===tab&&port===connection) stop();
 } finally {
  pending=false;
 }
}

chrome.action.onClicked.addListener(tab=>{
 if (tab.id===undefined||tab.incognito) return;
 if (selected===tab.id) { stop(); return; }
 stop();
 try {
  const connection=chrome.runtime.connectNative("why.nully.aperture.media");
  selected=tab.id;
  port=connection;
  connection.onDisconnect.addListener(()=>{
   if (port!==connection) return;
   stop();
  });
  chrome.action.setBadgeText({tabId:tab.id,text:"ON"}).catch(()=>{});
  interval=setInterval(update,1200);
  update();
 } catch (_) { stop(); }
});

chrome.tabs.onRemoved.addListener(tab=>{ if (selected===tab) stop(); });
chrome.tabs.onUpdated.addListener((tab,change)=>{ if (selected===tab&&change.status==="loading") stop(); });
