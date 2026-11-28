/* Local, opt-in previews. Never persist message content. */
(()=>{
"use strict";
const bridge=window.AudioDesk;
if(typeof bridge?.requestRecentNotifications!=="function")return;
const quick=document.getElementById("launcherRecentQuick"),drawer=document.getElementById("launcherRecentGrid");
if(!quick)return;
let current=null,stamp="";
const style=document.createElement("style");
style.textContent=`
:is(#launcherRecentQuick,#launcherRecentGrid) .ad-notification{grid-column:1/-1;box-sizing:border-box;width:100%;min-width:0;padding:3px 10px 9px 48px;color:inherit;display:flex;flex-direction:column;gap:4px;text-align:left}
:is(#launcherRecentQuick,#launcherRecentGrid) .ad-notification-title{font-size:11px;font-weight:650;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;color:inherit}
:is(#launcherRecentQuick,#launcherRecentGrid) .ad-notification-body{font-size:11px;line-height:1.4;opacity:.78;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden;overflow-wrap:anywhere}
:is(#launcherRecentQuick,#launcherRecentGrid) .ad-notification-reply{align-self:flex-start;padding:5px 10px;border:1px solid var(--ds-line, #8885);border-radius:9px;background:transparent;color:inherit;font:inherit;font-size:11px;min-height:30px}
:is(#launcherRecentQuick,#launcherRecentGrid) .ad-notification-reply:active{background:var(--ds-panel2,#8883)}
`;
style.textContent+="\n#launcherRecentGrid .ad-notification{padding:8px 0 0}";
document.head.append(style);
const setting=document.createElement("button");
setting.id="recentNotificationSettings";setting.type="button";setting.className="launcher-options-action";setting.textContent="Recent app notifications";
setting.onclick=()=>bridge.recentNotificationSettings();
document.getElementById("launcherFavoritesEdit")?.after(setting);
function active(){return launcherPage==="home"&&!document.hidden&&window.audioDeskForeground!==false&&(!quick.closest("[hidden]")||!!drawer&&!drawer.closest("[hidden]"))}
function apps(){return [quick,drawer].filter(el=>el&&!el.closest("[hidden]")).flatMap(el=>[...el.querySelectorAll("[data-launch-pkg]")]).filter(el=>!el.closest(".ad-notification"))}
function clear(){for(const el of document.querySelectorAll("#launcherRecentQuick .ad-notification,#launcherRecentGrid .ad-notification"))el.remove();stamp=""}
function render(){
 if(!active()||!current?.enabled){clear();return}
 const buttons=apps(),groups=current.groups||{};
 const next=JSON.stringify(buttons.map(b=>[b.closest("#launcherRecentGrid")?"drawer":"home",b.dataset.launchPkg,groups[b.dataset.launchPkg]||[]]));
 if(next===stamp&&document.querySelectorAll("#launcherRecentQuick .ad-notification,#launcherRecentGrid .ad-notification").length===buttons.reduce((n,b)=>n+Math.min(1,(groups[b.dataset.launchPkg]||[]).length),0))return;
 clear();stamp=next;
 const seen=new Set();
 for(const button of buttons){
  const pkg=button.dataset.launchPkg;const identity=(button.closest("#launcherRecentGrid")?"drawer:":"home:")+pkg;if(seen.has(identity))continue;seen.add(identity);
  const n=groups[pkg]?.[0];if(!n)continue;
  const box=document.createElement("div");box.className="ad-notification";
  const title=document.createElement("span");title.className="ad-notification-title";title.textContent=n.title||"Notification";
  const body=document.createElement("span");body.className="ad-notification-body";body.textContent=n.text||"";
  box.append(title,body);
  if(n.reply){const reply=document.createElement("button");reply.type="button";reply.className="ad-notification-reply";reply.textContent="Reply";reply.onclick=e=>{e.stopPropagation();bridge.replyToRecentNotification(pkg,n.key)};box.append(reply)}
  button.after(box);
 }
}
function request(){if(!active()){current=null;clear();return}
 const packages=[...new Set(apps().map(b=>b.dataset.launchPkg))].slice(0,24);
 bridge.requestRecentNotifications(JSON.stringify(packages));
}
window.receiveRecentNotifications=data=>{if(!active()){current=null;clear();return}current=data;render();setting.textContent=data.enabled?"Recent app notifications · "+(data.granted?"On":"Allow access"):"Recent app notifications"};
window.audioDeskRefreshRecentNotifications=request;
const observer=new MutationObserver(records=>{if(records.some(r=>[...r.addedNodes,...r.removedNodes].some(n=>n.nodeType===1&&(n.matches?.("[data-launch-pkg]")||n.querySelector?.("[data-launch-pkg]"))))){stamp="";request()}});
observer.observe(quick,{childList:true});
if(drawer){observer.observe(drawer,{childList:true});const wrapper=document.getElementById("launcherRecentDrawer");if(wrapper)new MutationObserver(request).observe(wrapper,{attributes:true,attributeFilter:["hidden"]})}
for(const event of ["launcher-page-changed","audio-desk-foreground","audio-desk-theme-changed"])window.addEventListener(event,request);
document.addEventListener("visibilitychange",request);
setInterval(request,4000);request();
})();
