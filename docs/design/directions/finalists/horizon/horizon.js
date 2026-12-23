/* HORIZON. One line, and light that stands on it. Used by drive.html, wake.html, states.html and rest.html.
 *
 *   HZ.screen({...})         a whole driving screen as HTML: calm, alert, second alert, lost source (the arguments stand at the function)
 *   HZ.source(p,{deg,...})   where the light for a bearing stands: every angle, every speed string, every screen size
 *   HZ.word(deg)             the place in words, from the same table as the picture
 *   HZ.eclipse / far / both / torn   direction unknown | general area | side unknown | cannot hear
 *   HZ.num(text, {...})      drawn figures: HZ.LIGHT (speed), HZ.HEAVY (distance), HZ.NARROW (long distances and ranges)
 *   HZ.pane({...})           the driving screen in small: floating window and widget; HZ.tiny draws its light
 *   HZ.glyph(state, size)    the live state in one colour on a 24 grid: notification, tile, log
 *   HZ.first({w,h,fs})       page 1 of the first run on any screen
 *   HZ.icon(size,{lab,r})    the launcher icon; HZ.mark(id,{lab}) its drawing on a 512 grid
 *   HZ.page / row / knob     the pages that are not the driving screen (rest.html)
 *
 * One rule: the line is always there, edge to edge, and always lit. Where something is heard a light stands on it, and the thing itself stands in the light as a silhouette.
 * Over the line = ahead. Under it = behind. At your side, as much over as under = beside you.
 * A sun with a sharp edge = the place is known; its middle lies at the true bearing from your number. A light behind a hill, no edge = only the sector is known: behind the crest ahead, behind its shoulder ahead left and right. Even light along all four edges = somewhere in the area. An eclipse, away from the line = direction unknown. The line snapped = cannot hear.
 * Nothing touches your number. */
window.HZ=(()=>{
/* ---------- figures. One pen, level cuts, open 6 and 9, every figure in a cell of the same width. The bars of 1 2 3 4 5 7 are the horizon. ---------- */
const NUM=(()=>{
 const {PI,cos,sin,hypot,abs,sign,min,max}=Math, r2=v=>Math.round(v*100)/100;
 const se=(cx,cy,a,b,n=2.3)=>d=>{const r=d*PI/180,c=cos(r),s=sin(r);return[cx+a*sign(c)*abs(c)**(2/n),cy+b*sign(s)*abs(s)**(2/n)]};
 const arc=(f,d0,d1,k=44)=>Array.from({length:k+1},(_,i)=>f(d0+(d1-d0)*i/k));
 const bez=(p,q,r,s,k=26)=>Array.from({length:k+1},(_,i)=>{const t=i/k,u=1-t;return[0,1].map(j=>u*u*u*p[j]+3*u*u*t*q[j]+3*u*t*t*r[j]+t*t*t*s[j])});
 const seg=(p,q,k=8)=>Array.from({length:k+1},(_,i)=>[0,1].map(j=>p[j]+(q[j]-p[j])*i/k));
 const poly=q=>'M'+q.map(a=>r2(a[0])+' '+r2(a[1])).join('L')+'Z';
 // one stroke -> outline. wide pen: sx on verticals, sy on horizontals; fa, fb = flare at the two ends
 function pen(p,{sx,sy,fa=0,fb=0,fl=22}){
  p=p.filter((a,i)=>!i||hypot(a[0]-p[i-1][0],a[1]-p[i-1][1])>.01);
  const L=[0];for(let i=1;i<p.length;i++)L.push(L[i-1]+hypot(p[i][0]-p[i-1][0],p[i][1]-p[i-1][1]));const T=L.at(-1),l=[],r=[];
  p.forEach((q,i)=>{const a=p[max(0,i-1)],b=p[min(p.length-1,i+1)],dx=b[0]-a[0],dy=b[1]-a[1],h=hypot(dx,dy)||1,tx=dx/h,ty=dy/h;
   const w=hypot(sx*ty,sy*tx)/2*(1+fa*max(0,1-L[i]/fl)**2+fb*max(0,1-(T-L[i])/fl)**2);
   l.push([q[0]-ty*w,q[1]+tx*w]);r.push([q[0]+ty*w,q[1]-tx*w])});
  return poly([...l,...r.reverse()])}
 const ring=(cx,cy,a,b,sx,sy)=>poly(arc(se(cx,cy,a+sx/2,b+sy/2),0,354,59))+poly(arc(se(cx,cy,a-sx/2,b-sy/2),0,354,59).reverse());
 // a slanted stroke with level cuts: from [xl,xr] at y0 to [xl,xr] at y1; bend pulls the middle to the left
 const slant=(a,y0,c,y1,bend=0)=>{const e=(p,q)=>Array.from({length:19},(_,i)=>{const t=i/18;return[p+(q-p)*t-bend*4*t*(1-t),y0+(y1-y0)*t]});return poly([...e(a[0],c[0]),...e(a[1],c[1]).reverse()])};
 function set({W,sx,sy,fl=.16,thin=1}){
  const G={},m=W/2,L=sx/2,R=W-sx/2,t=sy/2,b=100-sy/2,P={sx,sy},o=.8;
  const bh=62,cy=100-bh/2+o/2,bb=bh/2-t+o/2; // lower bowl
  G[0]=[ring(m,50,m-sx/2,50-t+o,sx,sy)];
  // 1 stands on its own piece of ground, so it fills its cell and nothing hops from 49 to 51
  {const x=W*.55;G[1]=[pen(seg([x,-2],[x,100]),P),pen(seg([x+sx*.1,sy*.42-2],[W*.12,27]),{sx:sx*.92*thin,sy:sy*1.02,fb:fl*.6}),pen(seg([W*.08,b],[W*.97,b]),{...P,fa:fl*.7,fb:fl*.7})];}
  {const u=se(m*.98,29+t*.2,W*.45-sx/2+W*.02,29-t+o);const q=arc(u,192,378),e=q.at(-1);const foot=[L*.9+sx*.05,b];
   G[2]=[pen([...q,...bez(e,[e[0]-3,e[1]+13],[W*.40,72],[foot[0]+1,b],22).slice(1)],{...P,fa:fl*.6}),pen(seg([W*.03,b],[W*.97,b]),{...P,fb:fl})];}
  {const y0=100-bh,xl=W*.33,D=[W*.93-xl,y0+sy],wx=sx*thin*hypot(...D)/D[1]*.94;G[3]=[pen(seg([W*.05,t],[W*.93,t]),{...P,fa:fl}),slant([W*.93-wx,W*.93],0,[xl,xl+wx],y0+sy),
    pen([...seg([xl+wx*.5,y0+t],[m*.92,y0+t],4),...arc(se(m*.94,cy,m*1.06-sx/2,bb),-90,157).slice(1)],{...P,fb:fl*.6})];}
  // 4: a thinner diagonal keeps the counter open in a blurred glance; its left corner is a point
  {const xs=W*.76,hb=sy*(thin<1?.92:1),y1=78;let x0=xs-sx*.3,k,wx;for(let i=0;i<5;i++){k=(x0+W*.02)/(y1-hb*.38);wx=sx*thin*hypot(k,1);x0=xs+sx/2-wx-.3-k*2}const X=y=>x0-k*y;G[4]=[pen(seg([xs,-2],[xs,102]),{...P,fb:fl*.5}),
    poly([[X(-2),-2],[X(-2)+wx,-2],[X(y1-hb)+wx,y1-hb],[xs,y1-hb],[xs,y1],[X(y1-hb*.38),y1],[X(y1-hb*.38),y1-hb*.38]]),poly([[xs,y1-hb],[W*1.0,y1-hb],[W*1.0,y1],[xs,y1]])];}
  {const x=W*.10+sx/2,h=64,c5=100-h/2+o/2,b5=h/2-t+o/2,cx=m*.95,a5=m*1.05-sx/2,q=se(cx,c5,a5,b5),d0=-(180-Math.acos(Math.min(1,(cx-x)/a5)**1.15)*180/PI);G[5]=[pen(seg([W*.90,t],[x-sx/2,t]),{...P,fa:fl}),slant([x-sx/2,x+sx/2],0,[x-sx/2-W*.02,x+sx/2-W*.02],Math.max(55,40+sy)),pen(arc(q,d0,157),{...P,fb:fl*.6})];}
  {G[6]=[ring(m,cy,m-sx/2,bb,sx,sy),pen(bez([L,cy+1],[L,cy-30],[W*.36,20],[W*.76,-7]),P)];}
  {const x=W*.24,D=[W*.95-x,100],wx=sx*hypot(...D)/D[1]*.96;G[7]=[pen(seg([W*.02,t],[W*.95,t]),{...P,fa:fl}),slant([W*.95-wx,W*.95],0,[x,x+wx*.96],100,W*.035)];}
  {const ym=46;G[8]=[ring(m,(ym+t-o)/2,W*.43-sx/2+W*.01,(ym-t+o)/2,sx*.98,sy),ring(m,(ym+b+o)/2,m-sx/2,(b-ym+o)/2,sx,sy)];}
  // NEAR and the marks of a range
  const V=(x,q={})=>pen(seg([x,0],[x,100]),{...P,...q}),H=(x0,x1,y,q={})=>pen(seg([x0,y],[x1,y]),{...P,...q});
  G.N=[V(L),V(R),slant([0,sx*1.12],0,[W-sx*1.12,W],100)];
  G.E=[V(L),H(L,W*.93,t,{fb:fl}),H(L,W*.84,49),H(L,W*.95,b,{fb:fl})];
  G.A=[slant([m-sx*.52,m+sx*.52],0,[-W*.03,-W*.03+sx*1.04],100),slant([m-sx*.52,m+sx*.52],0,[W*1.03-sx*1.04,W*1.03],100),H(W*.2,W*.8,71)];
  G.R=[V(L),pen([...seg([L,t],[m,t],3),...arc(se(m,(t+56-t)/2,m-sx/2,(56-2*t)/2),-90,90).slice(1),...seg([m,56-t],[L,56-t],3).slice(1)],P),slant([W*.40,W*.40+sx*1.06],52,[W*1.02-sx*1.08,W*1.02],100)];
  const adv={'–':W*.72,',':sx*1.12,'.':sx*1.12,'~':W*.62};
  G['–']=[H(0,W*.72,52)];
  {const r=sx*1.06;G['.']=[poly([[0,100-r],[r,100-r],[r,100],[0,100]])];G[',']=[poly([[0,100-r],[r,100-r],[r,103],[r*.62,118],[r*.06,118],[r*.34,101],[0,101]])];}
  {const w=W*.62,A=6.5;G['~']=[pen(Array.from({length:41},(_,j)=>{const q=j/40;return[q*w,54-A*sin(q*2*PI)]}),{sx:sy*.8,sy:sy*.72})];}
  return{G,adv,W,sx,sy}}
 // draw a string; h = digit height in px. returns {svg,w,x0}
 let uid=0;
 function draw(s,{h,set:S,gap=.13,x=0,y=0,anchor='start',edge='',fill}){
  let cx=0,out='';const k=h/100;[...String(s)].forEach(c=>{const W=S.adv[c]??S.W,q=S.G[c==='9'?6:c];if(!q)throw Error('no figure for '+c);
   out+=(c==='9'?`<g transform="translate(${r2(cx+S.W)} 100) scale(-1 -1)"${fill?` fill="url(#NID r)"`:''}>`:`<g transform="translate(${r2(cx)} 0)">`)+q.map(d=>`<path d="${d}"/>`).join('')+'</g>';cx+=W+gap*100*(S.adv[c]?.8:1)});
  const w=(cx-gap*100*(S.adv[String(s).at(-1)]?.8:1))*k,id='nz'+(++uid),x0=anchor==='middle'?x-w/2:anchor==='end'?x-w:x;
  const lg=(q,a,b)=>`<linearGradient id="${id}${q}" gradientUnits="userSpaceOnUse" x1="0" x2="0" y1="${a}" y2="${b}"><stop stop-color="var(--${fill[0]})"/><stop offset="1" stop-color="var(--${fill[1]})"/></linearGradient>`,gd=fill?lg('g',fill[2]??0,100)+lg('r',100-(fill[2]??0),0):'';if(fill)edge+=` fill="url(#${id}g)"`;
  out=out.replaceAll('NID r',id+'r');
  return{w,x0,svg:gd+`<clipPath id="${id}"><rect x="-20" y="-1" width="${r2(cx+60)}" height="${/,/.test(s)?125:101.6}"/></clipPath><g transform="translate(${r2(x0)} ${r2(y-h)}) scale(${r2(k*1000)/1000})"${edge}><g clip-path="url(#${id})">${out}</g></g>`}}
 return{set,draw}})();
const LIGHT=NUM.set({W:62,sx:10.4,sy:9.2}),LIGHT3=NUM.set({W:52,sx:10,sy:9}),HEAVY=NUM.set({W:67,sx:21.5,sy:17,fl:.05,thin:.78}),NARROW=NUM.set({W:55,sx:18.5,sy:15.5,fl:.05,thin:.78});
const num=(t,o)=>NUM.draw(t,o);
const v=n=>`var(--${n})`,f1=x=>Math.round(x*10)/10;let uid=0;const ID=c=>c+(++uid);
/* ---------- text widths. Commissioner, FLAR 100, per 1000: characters 32 to 126, then the dash, the dots, the apostrophe. Every fit and every line break is counted, not guessed. ---------- */
const TW={500:'191 247 395 688 567 902 749 211 395 395 460 592 237 424 246 421 657 441 560 575 605 578 611 504 611 611 246 246 572 572 572 418 886 702 654 685 738 597 565 731 755 297 306 683 577 959 757 816 637 816 683 592 567 730 647 980 699 600 677 385 405 385 617 493 600 531 593 491 581 527 400 547 580 266 266 557 264 883 585 598 599 589 412 459 415 568 521 807 551 523 504 419 271 419 572 598 739 237'.split(' ').map(Number),
 600:'191 255 415 693 570 920 759 218 403 403 466 595 244 425 255 427 661 450 564 579 609 580 614 513 615 614 255 255 575 575 575 423 889 711 660 684 737 598 569 730 756 309 315 692 580 961 757 815 644 815 690 596 574 729 655 988 709 607 682 396 412 396 625 523 600 533 594 488 583 527 404 549 583 273 273 567 271 884 588 598 599 590 416 463 418 572 530 816 562 532 510 432 277 432 575 606 765 244'.split(' ').map(Number),
 700:'191 265 436 698 575 940 770 226 412 412 472 599 250 426 264 433 665 459 569 583 614 583 617 522 619 617 264 264 579 579 579 428 892 721 666 684 737 600 573 728 757 322 325 702 584 963 757 814 652 814 697 601 583 729 663 997 721 616 687 407 419 407 632 556 600 533 595 485 586 527 409 552 587 280 281 579 278 886 592 598 600 591 422 466 423 578 540 825 574 542 516 446 283 446 579 614 793 250'.split(' ').map(Number)};
const tw=(t,s,w=600)=>[...String(t).replace(/&amp;/g,'&')].reduce((n,c)=>{const i=c.charCodeAt(0)-32,q=i<95?i:95+'–…’'.indexOf(c);return n+(TW[w]||TW[600])[q]},0)*s/1000;
// break a line at the space that makes the two halves most alike
const halves=(t,s=1,w=600)=>{let best=[t],m=1e9;[...t.matchAll(/ /g)].forEach(({index:i})=>{const q=[t.slice(0,i),t.slice(i+1)],k=Math.max(...q.map(l=>tw(l,s,w)));if(k<m){m=k;best=q}});return best};
// one line if it fits at a size between s and min, else two lines at s (smaller only if a half is still too long)
const fit=(t,s,max,{min=s,w=600}={})=>{const one=s*Math.min(1,max/tw(t,s,w));if(one>=min||!t.includes(' '))return{s:Math.floor(Math.max(one,1)*10)/10,l:[t]};const l=halves(t,s,w),k=Math.max(...l.map(q=>tw(q,s,w)));return{s:Math.floor(s*Math.min(1,max/k)*10)/10,l}};

/* ---------- places. One table per screen shape; nothing on a screen moves out of its place. ---------- */
const PLACE={
 // Y the line | box: left and right border of the scene | x your seat | dig height of your number | mph its unit | gap air between number and what stands over it
 // sun [radius, the thing in it, air to your number], both smaller where the screen is narrow | rough: a light behind a hill, over your number [half length, height, sag], behind its shoulder [half width, height]
 // words | band: the second message, below and above | keys
 p:{w:412,h:915,Y:592,low:798,box:[0,412],x:206,dig:88,mph:[27,22],gap:15,pic:72,sun:[57,74,13],side:[104,128],rough:[178,150,26,124,136],tear:1,
    words:{x:206,a:'middle',max:376,name:[92,42,34],num:[222,106],unit:40,where:[266,30,26],trend:[299,25],ring:[210,88,88,104],pic:72},band:{s:22,below:[728,30],above:[350,30],w:384},
    state:[206,'middle',662,28],light:206,keys:{x:[18,118,218,318],w:76,y:796,h:84,line:846,icon:40,label:20}},
 // sideways: words over keys on the left; on the right the same scene as upright, in its own box
 l:{w:915,h:412,Y:280,low:408,box:[396,915],x:644,dig:100,mph:[26,22],gap:14,pic:72,sun:[56,72,13],side:[104,112],rough:[176,124,24,122,114],tear:.55,
    words:{x:48,a:'start',max:334,wide:376,name:[72,42,34],num:[194,108],unit:38,where:[231,29,26],trend:[259,24],ring:[143,57,57,72],pic:66},band:{s:22,below:[366,26],above:[70,30],w:440},
    state:[644,'middle',344,28],light:644,keys:{x:[40,140,240,340],w:76,y:312,h:82,line:361,icon:38,label:20}},
 s:{w:640,h:360,Y:220,low:356,box:[334,640],x:487,dig:66,mph:[22,20],gap:12,pic:66,sun:[46,66,8],side:[84,92],rough:[146,104,18,96,96],tear:.42,
    words:{x:28,a:'start',max:288,wide:384,name:[60,34,32],num:[148,76],unit:30,where:[181,26,23],trend:[207,22],ring:[119,48,48,66],pic:66},band:{s:20,below:[325,22],above:[52,24],w:250,min:19,one:300},
    state:[487,'middle',272,26],light:487,keys:{x:[24,100,176,252],w:64,y:246,h:88,line:289,icon:38,label:19,two:1}},
 // small upright phone
 q:{w:360,h:640,Y:398,low:525,box:[0,360],x:180,dig:70,mph:[23,20],gap:12,pic:66,sun:[48,66,6],side:[88,96],rough:[152,112,20,106,106],tear:.6,
    words:{x:180,a:'middle',max:338,name:[68,34,32],num:[160,80],unit:32,where:[191,26,25],trend:[216,22],ring:[143,57,57,72],pic:66},band:{s:20,below:[492,21],above:[250,22],w:340},
    state:[180,'middle',450,26],light:180,keys:{x:[18,104,190,276],w:66,y:528,h:98,line:572,icon:38,label:19,two:1}},
 // 412 x 915 at font scale 2.0 (Android 14 sizes): every word grows, the distance grows a little, nothing shrinks
 b:{w:412,h:915,Y:606,low:756,box:[0,412],x:206,dig:88,mph:[37,35],gap:15,pic:72,sun:[57,74,10],side:[104,110],rough:[178,130,26,124,122],tear:.8,
    words:{x:206,a:'middle',max:388,name:[96,49,45],num:[222,110],unit:46,where:[270,41,38],trend:[312,36],ring:[192,74,74,90],pic:72},band:{s:32,below:[698,34],above:[362,34],w:384},
    state:[206,'middle',698,39],light:206,keys:{x:[18,118,218,318],w:76,y:764,h:124,line:813,icon:40,label:32,two:1}}};
/* ---------- where the light stands. Everything follows from the bearing, the speed string and the screen. ----------
 * The word and the picture come from one direction, the app's own table (KnownSiteIndex.kt): 22.5, 67.5, 112.5 degrees. 157.5 only moves the light, the word stays Behind. */
const zone=a=>a<=22.5?'ahead':a<67.5?'front':a<=112.5?'beside':a<157.5?'rear':'behind';
const turn=deg=>{const d=((deg+180)%360+360)%360-180;return{a:Math.abs(d),e:d<0?-1:1}};
const word=(deg,{side=1}={})=>{const{a,e}=turn(deg),z=zone(a),s=side?e<0?', left':', right':'';return{ahead:'Ahead',front:'Ahead'+s,beside:'Beside you'+s,rear:'Behind',behind:'Behind'}[z]};
// half the width of your number
const seatW=(p,t)=>{const n=String(t??'').length;return n?(n>2?p.dig*(n*.52+(n-1)*.15):p.dig*(n*.62+(n-1)*.17))/2:0};
/* deg: bearing, 0 ahead, right positive. sector: only the sector is known. small: the second alert.
 * A known point is a sun: a disc with a sharp edge. Its middle lies at the true bearing from the foot of your number, just as far out as it must be to clear the figures.
 *   So it runs round you without a jump: over the number, down the side, on the line when it is beside you, under the line when it is behind. One formula for every angle, speed string and screen.
 * lit 'weak': no light at all, so the thing itself is drawn a quarter larger.
 * A sector is a sun you do not see: the light is somewhere behind that hill. Wide, low, no edge. */
function source(p,{deg=0,sector=0,speed,small=0,lit}={}){
 const{a,e}=turn(deg),z=zone(a),up=a<=90,u=up?1:-1,N=seatW(p,speed),M=p.mph[1]*1.04,[x0,x1]=p.box,room=(e>0?x1-p.x:p.x-x0),k=small?.62:1,P=p.pic*(small?.66:lit==='weak'&&p.h>p.w?1.25:1);
 if(!sector){
  const[r0,z0,air]=p.sun,under=(p.low-p.Y-p.mph[0]-5-Math.min(air,6))/2,r=Math.min(small?r0*.62:Math.min(r0,(room-N-air-2)/2),up?999:Math.max(28,under)),g=small?Math.min(air,8):!up&&under<r0?Math.min(air,6):air,w=up?N:M,h=up?p.dig:p.mph[0]+5,s=Math.sin(a*Math.PI/180),c=Math.abs(Math.cos(a*Math.PI/180)),D=r+g;
  // the way out along the bearing until the disc clears the box round your number (above the line) or its unit (below)
  const free=q=>Math.hypot(Math.max(0,q*s-w),Math.max(0,q*c-h))>=D;let q=D;while(!free(q)&&q<900)q+=.5;
  let x=q*s,y=q*c;if(z==='beside'||z==='rear'){const t=z==='beside'?1:(157.5-a)/45;x=Math.max(x,t*(N+D))}   // level with your number it clears the number, not only the unit
  x=p.x+e*Math.min(x,room-r-2);y=p.Y-u*y;
  return{z,e,up,sun:1,x,y,r,seat:[w,h,room],pic:[x,y,small?z0*r/r0*1.04:Math.max(66,z0*r/r0)],box:[x-r,x+r,y-r,y+r]}}
 if(z==='beside'){const x=p.h>p.w?(e<0?x0:x1):p.x+e*(N+26+p.side[0]*.7),d=Math.min(N+P/2+28,room-P/2-6);return{z,e,up:1,wing:1,x,y:p.Y,pic:[p.x+e*d,p.Y-2.5-P*.4375,P],box:[p.x+e*d-P/2,p.x+e*d+P/2,p.Y-p.side[1]*.8,p.Y+p.side[1]*.8]}}
 const top=p.Y-p.dig-p.gap,low=p.Y+p.mph[0]+p.gap*.8,R=p.rough;
 if(z==='ahead'||z==='behind'){const L=R[0]*(small?.6:1)*(up?1:.86),Gy=R[1]*k*(up?1:.78),y=up?top:low,S=R[2]*(small?.6:1);return{z,e,up,hill:1,x:p.x,y,L,S,foot:0,rx:L*1.12,ry:Gy,pic:[p.x,y-u*(P*.4375+(up?1:7)),P],box:[p.x-L*.8,p.x+L*.8,...(up?[y-Gy*.8,y+4]:[y-4,y+Gy*.8])]}}
 // to one side it is the same hill, and the light stands behind its shoulder: at 45 degrees from the foot of your number, where a known point at 45 degrees stands. The ridge falls away from you, everything bright stays over it
 const wide=p.w>p.h,rx=R[3]*k*1.0,Gy=R[4]*k*(up?1:.8),y0=up?top:low,sag=d=>R[2]*(d/R[0])**2,d=Math.min(Math.abs(p.Y-y0)+P*.3,room-(wide?rx*.8:P/2+10)),x=p.x+e*d,y=y0+u*sag(d);
 return{z,e,up,hill:1,x,y,L:rx*1.04,cx:p.x,cy:y0,cl:R[0],S:R[2],rx,ry:Gy,pic:[x,y-u*(P*.4375+(up?.5:7)),P],box:[x-rx*.8,x+rx*.8,...(up?[y-Gy*.8,y+4]:[y-4,y+Gy*.8])]}}
// two suns must not touch, and nothing may lie on a glow
const clash=(A,B,m=6)=>A&&B&&(A.sun&&B.sun?Math.hypot(A.x-B.x,A.y-B.y)<A.r+B.r+m:A.box[0]-m<B.box[1]&&B.box[0]-m<A.box[1]&&A.box[2]-m<B.box[3]&&B.box[2]-m<A.box[3]);
const path=q=>'M'+q.map(a=>f1(a[0])+' '+f1(a[1])).join('L');
const curve=(x0,x1,f,n=72)=>path(Array.from({length:n+1},(_,i)=>{const x=x0+(x1-x0)*i/n;return[x,f(x)]}));
/* ---------- paint ---------- */
const stops=q=>q.map(([o,c,a])=>`<stop offset="${f1(o*1000)/1000}" stop-color="${c[0]==='#'?c:v(c)}"${a==null?'':` stop-opacity="${f1(a*1000)/1000}"`}/>`).join('');
const rad=(id,x,y,rx,ry,q)=>`<radialGradient id="${id}" gradientUnits="userSpaceOnUse" cx="0" cy="0" r="1" gradientTransform="translate(${f1(x)} ${f1(y)}) scale(${f1(rx)} ${f1(ry)})">${stops(q)}</radialGradient>`;
const linv=(id,y0,y1,q)=>`<linearGradient id="${id}" gradientUnits="userSpaceOnUse" x1="0" x2="0" y1="${f1(y0)}" y2="${f1(y1)}">${stops(q)}</linearGradient>`;
const linh=(id,x0,x1,q)=>`<linearGradient id="${id}" gradientUnits="userSpaceOnUse" y1="0" y2="0" x1="${f1(x0)}" x2="${f1(x1)}">${stops(q)}</linearGradient>`;
const lina=(id,x0,y0,x1,y1,q)=>`<linearGradient id="${id}" gradientUnits="userSpaceOnUse" x1="${f1(x0)}" y1="${f1(y0)}" x2="${f1(x1)}" y2="${f1(y1)}">${stops(q)}</linearGradient>`;
// where a pictogram touches the ground, on its 48 grid
const FOOT={camera:[5.7,45],patrol:[21,45],router:[24,45],report:[14,44],aircraft:[30,45],r8:[37,45],custom:[20,45],memory:[20,43]};
const BELL=HK.G.muteone.solid.replace(/zM30\.97 8\.85[\s\S]*?z"/,'z"');   // the bell without its cross: this alert sounds
const pic=(kind,x,y,s,{mode='solid',c='sun-text',o=1}={})=>`<svg x="${f1(x-s/2)}" y="${f1(y-s/2)}" width="${s}" height="${s}" viewBox="0 0 48 48" style="color:${v(c)}"${o<1?` opacity="${o}"`:''} data-pic>${kind==='bell'?BELL:HK.glyph(kind,mode)}</svg>`;
// stand a pictogram with its foot on (x,y)
const stand=(kind,x,y,s,o={})=>{const f=o.centre?[24,FOOT[kind][1]]:FOOT[kind];return pic(kind,x+(24-f[0])*s/48,y+(24-f[1])*s/48,s,o)};
const text=(t,x,y,s,{w=600,c='bone',a='start',al=0,ls=0}={})=>`<text x="${f1(x)}" y="${f1(y)}" font-size="${s}" font-weight="${w}" fill="${v(c)}" text-anchor="${a}"${al?' data-alert':''}${ls?` letter-spacing="${ls}"`:''}>${t}</text>`;
/* ---------- how a light is lit ----------
 * full: it is on and you hear it: solid light, the thing is a dark silhouette in it. low: the second alert.
 * mute: the light is out. What is left is a broken outline and a hollow picture; the distance goes grey. The same by day and at night.
 * weak: never lit. A thin closed outline in bone and a hollow picture. gone: passed. */
const LIT={full:{fill:['sun-5','sun-2','sun-1','sun-1'],rim:'sun-1',w:2.6,pic:'ink'},low:{fill:['sun-3','sun-5','sun-2','sun-2'],rim:'sun-2',w:2.6,pic:'ink'},
 mute:{rim:'sun-2',w:3.5,dash:'11 8',pic:'sun-text',mode:'outline'},weak:{rim:'bone-2',w:3,pic:'bone',mode:'outline'},gone:{rim:'bone-2',w:3.2,pic:'bone-2',mode:'outline'}};
const small=k=>(k==='camera'||k==='memory'||k==='patrol'||k==='router'||k==='aircraft'||k==='r8'?1:0);
// the thing itself. While the light is still rising, the part with no light behind it is drawn in light: nothing is ever missing
function ink(S,F,L,d,h=1){if(!F.kind)return'';const[x,y,z]=S.pic,id=ID('i'),m=L.mode?(z<56&&small(F.kind)?L.mode+'24':L.mode):z<56&&small(F.kind)?'solid24':'solid',dx=F.kind==='patrol'?z*.03:0,draw=c=>pic(F.kind,x+dx,y,z,{mode:m,c});
 if(L.pic!=='ink')return draw(L.pic);if(h>=1)return draw('ink');
 return`<g>${draw('sun-text')}</g>`+(d&&h>.02?`<defs><clipPath id="${id}"><path d="${d}"/></clipPath></defs><g clip-path="url(#${id})">${draw('ink')}</g>`:'')}
/* a known point: the sun, risen where the thing is. Its edge is sharp. g: the breath, only the air round it. h < 1: it is still coming up over the line (behind you: going down under it) */
function sun(p,S,F){const L=LIT[F.lit||'full'],h=F.h??1,g=F.g??1,id=ID('u'),{r}=S,u=S.up?1:-1,flat=Math.abs(S.y-p.Y)<r,R=flat&&h<1?r*Math.max(0,h):r,mid=S.z==='ahead'||S.z==='behind',Q=mid&&S.seat?p.Y-u*(S.seat[1]+4):p.Y,y=flat?S.y:S.y+u*(1-h)*(Math.abs(S.y-Q)+r+3),c=L.fill,
 // it comes up over the line beside your number and goes round it to its place; straight ahead it comes up over the figures. It never passes behind a figure
  need=S.seat&&h<1&&!flat&&!mid?(o=>o>=r+6?0:S.seat[0]+Math.sqrt((r+6)**2-o*o))(Math.max(0,Math.abs(y-p.Y)*(u*(p.Y-y)>0?1:0)-S.seat[1])):0,x=need?p.x+S.e*Math.max(Math.abs(S.x-p.x),Math.min(need,S.seat[2]-r-2)):S.x;if(h<.02)return ink(S,F,L,'',0);
 // the air round it: a narrow ring, the same on every side, that ends 2 dp before the figures, and a wide one that leans away from them. So your number keeps its dark ground
 const[bw,bh]=S.seat||[],nx=S.seat?x-Math.max(p.x-bw,Math.min(p.x+bw,x)):0,ny=S.seat?y-(S.up?Math.max(p.Y-bh,Math.min(p.Y,y)):Math.max(p.Y,Math.min(p.Y+bh,y))):0,nd=S.seat?Math.hypot(nx,ny)||1:1e3,
  Ra=R+Math.min(R*.62,Math.max(6,nd-R-2)),o=S.seat?Math.max(0,Math.min(R*.45,(R*1.74-nd+2)/2)):0,Rh=R*1.74-o,hx=x+nx/nd*o,hy=y+ny/nd*o,t0=(R-o)/Rh,ta=R/Ra;
 const d=`M${f1(x-R)} ${f1(y)}a${f1(R)} ${f1(R)} 0 1 0 ${f1(2*R)} 0a${f1(R)} ${f1(R)} 0 1 0 ${f1(-2*R)} 0Z`,cut=h<1&&!flat;
 return(cut?`<defs><clipPath id="${id}k"><rect x="0" y="${S.up?0:f1(Q)}" width="${p.w}" height="${S.up?f1(Q):p.h}"/></clipPath></defs><g clip-path="url(#${id}k)">`:'')
  +(c?`<defs>${rad(id+'c',hx,hy,Rh,Rh,[[0,'sun-5',.6*g],[t0,'sun-5',.56*g],[t0+(1-t0)*.36,'sun-3',.42*g],[t0+(1-t0)*.7,'sun-3',.16*g],[1,'sun-3',0]])}${rad(id+'a',x,y,Ra,Ra,[[0,c[1],.9*g],[ta,c[1],.86*g],[ta+(1-ta)*.4,c[1],.4*g],[1,'sun-3',0]])}${linv(id,y-R,y+R,[[0,c[1]],[.52,c[2]],[1,c[3]]])}</defs><circle cx="${f1(hx)}" cy="${f1(hy)}" r="${f1(Rh)}" fill="url(#${id}c)" class="glow"/><circle cx="${f1(x)}" cy="${f1(y)}" r="${f1(Ra)}" fill="url(#${id}a)" class="glow"/><path d="${d}" fill="url(#${id})"/>`
   :`<circle cx="${f1(x)}" cy="${f1(y)}" r="${f1(R-2)}" fill="none" stroke="${v(L.rim)}" stroke-width="${L.w}"${L.dash?` stroke-dasharray="${f1((R-2)*Math.PI*2/(L.w>3.2?18:16)*.6)} ${f1((R-2)*Math.PI*2/(L.w>3.2?18:16)*.4)}"`:''}/>`)+(cut?'</g>':'')+(L.pic==='ink'&&h<1?`<g>${ink({pic:S.pic},F,{...L,pic:'sun-text'},'')}</g><defs>${cut?`<clipPath id="${id}m"><rect x="0" y="${S.up?0:f1(Q)}" width="${p.w}" height="${S.up?f1(Q):p.h}"/></clipPath>`:''}<clipPath id="${id}p"${cut?` clip-path="url(#${id}m)"`:''}><path d="${d}"/></clipPath></defs><g clip-path="url(#${id}p)">${ink({pic:S.pic},F,L,'')}</g>`:ink(S,F,L))}
/* a sector: the light stands behind a hill. You see where the sky is bright, not what it stands on. No upper edge, no point */
function hill(p,S,F){const L=LIT[F.lit||'full'],h=F.h??1,g=F.g??1,u=S.up?1:-1,id=ID('s'),n=64,pts=Array.from({length:n+1},(_,i)=>{const x=S.x+(i/n*2-1)*S.L;return[x,(S.cy??S.y)+u*S.S*((x-(S.cx??S.x))/(S.cl??S.L))**2]}),
  ry=S.ry*(.55+.45*h),rx=S.rx*(.7+.3*h),A=S.x,cy=S.y,c=L.fill,x0=A-rx,x1=A+rx,y1=cy-u*ry;
 const sky=`M${f1(x0)} ${f1(y1)}L${f1(x0)} ${f1(pts[0][1])}L${pts.map(q=>f1(q[0])+' '+f1(q[1])).join('L')}L${f1(x1)} ${f1(pts[n][1])}L${f1(x1)} ${f1(y1)}Z`,ridge=path(pts);
 const fade=[[0,L.rim,0],[.16,L.rim,.55],[.34,L.rim,1],[.66,L.rim,1],[.84,L.rim,.55],[1,L.rim,0]];
 return(c&&h>.02?`<defs>${rad(id,A,cy,rx,ry,[[0,c[3]],[.2+.12*g,c[2]],[.38+.16*g,c[1],.96],[.62+.1*g,c[0],.62],[.86,'sun-3',.2],[1,'sun-3',0]])}${rad(id+'n',A,S.y,Math.min(rx*.84,S.pic[2]*2),ry*.86,[[0,c[2]],[.34,c[2],.96],[.6,c[1],.7],[.82,c[0],.3],[1,c[0],0]])}</defs><path d="${sky}" fill="url(#${id})" class="fill"/><path d="${sky}" fill="url(#${id}n)" class="nfill"/>`:'')
  +`<defs>${linh(id+'e',S.x-S.L,S.x+S.L,fade)}</defs><path d="${ridge}" fill="none" stroke="url(#${id}e)" stroke-width="${L.fill?4.5:L.w+.5}"${L.dash?` stroke-dasharray="${L.dash}"`:''}/>`+(L.pic==='ink'&&h<.9?pic(F.kind,...S.pic,{c:h>.02?'ink':'sun-text',mode:S.pic[2]<56&&small(F.kind)?'solid24':'solid'}):ink(S,F,L))}
/* beside you, side unknown: the same soft light at both your sides. No edge, no tip, no picture in it. only: the one side that is known, when the place is not */
function both(p,{speed:t,lit='full',h=1,g=1,only=0}={}){const L=LIT[lit],tall=p.h>p.w,G=p.side[1]*1.42*h,N=seatW(p,t),W=tall?Math.min(p.x-N-14,112):Math.min(104,(p.x-p.box[0]-N-16)/1.28),id=ID('t'),c=L.fill;
 return(only?[only]:[-1,1]).map((e,i)=>{const x=tall?(e<0?p.box[0]:p.box[1]):p.x+e*(N+14+W*.64);if(!c)return`<path d="M${f1(x-e*W*.35)} ${f1(p.Y-G*.7)}Q${f1(x-e*W*.75)} ${p.Y} ${f1(x-e*W*.35)} ${f1(p.Y+G*.7)}" fill="none" stroke="${v(L.rim)}" stroke-width="4" stroke-dasharray="${L.dash||''}"/>`;
  return`<defs>${rad(id+i,x,p.Y,tall?W:W*.64,G,[[0,c[2]],[.16+.1*g,c[2],.96],[.40+.08*g,c[1],.86],[.66,c[0],.44],[1,'sun-3',0]])}</defs><rect x="${f1(x-W)}" y="${f1(p.Y-G)}" width="${f1(2*W)}" height="${f1(2*G)}" fill="url(#${id}${i})" class="broad"/>`}).join('')}
const draw=(p,S,F,t)=>S.sun?sun(p,S,F):S.hill?hill(p,S,F):both(p,{speed:t,lit:F.lit,h:F.h,g:F.g,only:S.e});
/* direction unknown: an eclipse. The sun has no place on the horizon; it stands by itself where the distance would be, dark inside, light all round, the same on every side, and the thing is in it */
function eclipse(cx,cy,rx,ry,kind,z,{lit='full',h=1,g=1}={}){const L=LIT[lit],on=!!L.fill,id=ID('c'),K=1.95;
 return(on?`<defs>${rad(id,cx,cy,rx*K,ry*K,[[0,'sun-3',0],[.49,'sun-3',0],[.505,'sun-2',.95*h],[.56,'sun-2',.62*g*h],[.64,'sun-3',.62*g*h],[.80,'sun-3',.24*g*h],[1,'sun-3',0]])}</defs><ellipse cx="${f1(cx)}" cy="${f1(cy)}" rx="${f1(rx*K)}" ry="${f1(ry*K)}" fill="url(#${id})" class="glow"/>`:'')
  +`<ellipse cx="${f1(cx)}" cy="${f1(cy)}" rx="${rx}" ry="${ry}" fill="${v('dark')}" stroke="${v(L.rim)}" stroke-width="${on?5.5:L.w}"${L.dash?` stroke-dasharray="${L.dash}"`:''}/>`+pic(kind,cx+(kind==='patrol'?z*.03:0),cy-z*.02,z,{c:on?'sun-text':L.pic,mode:L.mode||(z<56?'solid24':'solid')})}
/* general area only: dim light along all four edges of the screen, the same on every side: it is somewhere round you. No bright spot, no brighter half, no hill, no thing. Four strips, one gradient */
function far(p,{h=1,k=1}={}){const id=ID('a'),w=p.w,H=p.h,G=(w>H?.2*H:.2*w)*k,q=[[0,'sun-2',.50*h],[.05,'sun-2',.41*h],[.15,'sun-5',.35*h],[.32,'sun-5',.18*h],[.55,'sun-3',.10*h],[.8,'sun-3',.03*h],[1,'sun-3',0]];
 const box=(x,y,a,b,n)=>`<rect x="${f1(x)}" y="${f1(y)}" width="${f1(a)}" height="${f1(b)}" fill="url(#${id}${n})"/>`;
 return`<defs>${linv(id+'t',0,G,q)}${linv(id+'b',H,H-G,q)}${linh(id+'l',0,G,q)}${linh(id+'r',w,w-G,q)}</defs><g class="edge">${box(0,0,w,G,'t')}${box(0,H-G,w,G,'b')}${box(0,0,G,H,'l')}${box(w-G,0,G,H,'r')}</g>`}
// Cannot hear: the line has snapped. Two loose cold ends, nothing under your number, no warm light anywhere.
function torn(p,{gap=p.dig*1.1,w=10.5,k=p.tear,left=1,right=1,cx=p.x}={}){const Y=p.Y,end=(s,n)=>{const a=cx+s*gap,E=s<0?-6:p.w+6,q=x=>f1(a-s*x*k),y=h=>f1(Y+h*k),
  strand=([x,h,b,o,sw])=>`<path d="M${q(-34)} ${f1(Y+o*k)}C${q(-8)} ${f1(Y+o*k)} ${q(b)} ${y(h*.3)} ${q(x)} ${y(h)}" stroke-width="${f1(sw*w/10.5)}"/>`;
  return`<path d="M${E} ${Y}H${q(-33)}" stroke-width="${w}"/>${n.map(strand).join('')}`};
 return`<g fill="none" stroke="${v('cold')}">`+(left?end(-1,[[12,62,13,-1.7,7],[-7,42,2,3.4,3.4]]):'')+(right?end(1,[[10,38,11,-1.7,7],[-11,54,1,3.4,3.4]]):'')+'</g>'}

/* The sky: twilight as it looks from an airliner. Five flat ellipses of light behind the horizon, one inside the other: night, steel, brick, amber, fire. The last two hug the line: behind the figures it stays dark enough to read them (7:1).
 * Then a few long strata: dark haze in front of the light, thin clouds lit from below. All static: bake once per size as a dithered bitmap.
/* The sky: twilight as it looks from an airliner. Five flat ellipses of light behind the horizon, one inside the other: night, steel, brick, amber, fire. The last two hug the line: behind the figures it stays dark enough to read them (7:1).
 * Then a few long strata: dark haze in front of the light, thin clouds lit from below. All static: bake once per size as a dithered bitmap.
 * cold = the night, it stays in an alert. warm = the first light, it goes to the source. [colour, how much of it is warm, half width, height, strength] */
const SOFT=[[0,1],[.3,.7],[.63,.23],[1,0]],SKY=[['sky-1',0,600,430,1],['sky-2',.72,560,235,.92],['sky-3',1,520,100,.95],['sky-4',1,470,19,1],['sky-5',1,330,6.5,1]];
function sky(p,{warm=1,cold=1,cx=p.light,grain=1}={}){const id=ID('d'),kx=Math.max(.95,p.w/640),ky=p.w>p.h?.66+.12*p.Y/280:p.Y/592;
 return SKY.map(([c,m,rx,ry,k],n)=>{const o=m*warm+(1-m)*cold;return o<.01?'':`<defs>${rad(id+n,cx,p.Y,rx*kx,ry*ky,SOFT.map(([a,b])=>[a,c,b*o*k]))}</defs><rect width="${p.w}" height="${p.Y}" fill="url(#${id}${n})"/>`}).join('')
  +(grain?`<filter id="${id}n" x="0" y="0" width="100%" height="100%" filterUnits="objectBoundingBox"><feTurbulence type="fractalNoise" baseFrequency="1.1" numOctaves="1" seed="4"/><feColorMatrix values="0 0 0 0 .95  0 0 0 0 .82  0 0 0 0 .8  .9 .9 0 0 -.78"/></filter><g opacity=".05" filter="url(#${id}n)" pointer-events="none"><rect width="${p.w}" height="${p.Y}" fill="none" stroke="#000" stroke-opacity="0"/></g>`:'')}
// [x, height over the line, half length, half thickness, colour, strength]. None of them crosses a figure.
const STRATA={p:[[4,50,142,5,'haze',.9],[404,67,132,5,'haze',.85],[6,37.5,122,1.5,'sun-1',.7],[402,54.5,112,1.4,'sun-1',.55],[-6,104,110,3.5,'haze',.6],[420,118,130,3.5,'haze',.55]],
 l:[[236,46,330,5.5,'haze',.9],[70,66,230,5,'haze',.75],[846,58,150,5,'haze',.85],[262,33,240,1.7,'sun-1',.65],[60,54,190,1.4,'sun-1',.45],[852,45,126,1.4,'sun-1',.5],[330,84,220,3.5,'haze',.5]],
 q:[[4,42,118,4.5,'haze',.9],[354,56,108,4.5,'haze',.85],[4,31,104,1.4,'sun-1',.7],[352,45,96,1.3,'sun-1',.55]]};STRATA.b=STRATA.p;STRATA.s=STRATA.l.map(([x,...r])=>[x*.7,...r]);
function strata(p,k=1){const L=STRATA[Object.keys(PLACE).find(n=>PLACE[n]===p)]||[];return L.map(([x,y,rx,ry,c,a])=>{const id=ID('c');return`<defs>${rad(id,x,p.Y-y,rx,ry,[[0,c,a*k],[.45,c,a*k*.72],[.8,c,a*k*.2],[1,c,0]])}</defs><rect x="${x-rx}" y="${f1(p.Y-y-ry)}" width="${2*rx}" height="${2*ry}" fill="url(#${id})"/>`}).join('')}
// The road in front of you takes a little of the light. (x, strength)
const shine=(p,x,k=1,rx=210,ry=84,y=p.Y)=>{const id=ID('q');return`<defs>${rad(id,x,y,rx,ry,[[0,'sun-3',.42*k],[.3,'sun-3',.17*k],[.65,'sun-3',.05*k],[1,'sun-3',0]])}</defs><rect y="${y}" width="${p.w}" height="${ry}" fill="url(#${id})"/>`};
/* The line. It is lit from edge to edge, always; thickest and brightest where the light is: under you when nothing is heard, at the source when something is.
 * cx: where. even: the same everywhere (direction unknown, general area). dim: the light is out (muted, weak, passed). edges: the light stands at both sides. rest: after half a minute of calm the far ends go down */
function line(p,{cx=p.light,hot=0,w0=2.8,w1=5.8,s=p.w*.34,dim=0,edges=0,even=0,rest=0}={}){const id=ID('l'),B=edges?[p.box?p.box[0]:-6,p.w+6]:[cx],g=x=>even?0:Math.max(...B.map(c=>Math.exp(-(((x-c)/s)**2)))),t=x=>(w0+(w1-w0)*g(x))/2,up=curve(-2,p.w+2,x=>p.Y-t(x),60),dn=curve(p.w+2,-2,x=>p.Y+t(x),60).slice(1),lo=rest?'line-0':'line-2';
 return`<defs>${edges?linh(id,B[0],B[1],[[0,'line'],[.5,'line-2'],[1,'line']]):linh(id,cx-p.w*.62,cx+p.w*.62,[[0,lo],[.5,dim||even?'line-2':'line'],[1,lo]])}${hot?rad(id+'h',cx,p.Y,p.w*.24,20,[[0,'line-3',1],[.5,'line-3',.7],[1,'line-3',0]]):''}</defs><path d="${up}L${dn}Z" fill="url(#${id})"/>${hot?`<ellipse cx="${f1(cx)}" cy="${p.Y}" rx="${f1(p.w*.24)}" ry="3.4" fill="url(#${id}h)" opacity="${f1(hot*100)/100}"/>`:''}`}
// you: the number stands on the line, its unit hangs under it. Always the same seat.
function speed(p,t,{c='bone'}={}){if(t==null)return'';const w3=String(t).length>2,o={h:p.dig,set:w3?LIGHT3:LIGHT,gap:w3?.15:.17,x:p.x,y:p.Y-2.2,anchor:'middle'};
 return`<g role="img" aria-label="${t} miles per hour" data-num="${c}">${num(t,{...o,fill:[c,c==='bone'?'bone-lit':c,40]}).svg}</g>`+text('mph',p.x,p.Y+p.mph[0],p.mph[1],{w:500,c,a:'middle'})}

/* ---------- the words: what, how far, where, one helper. Returns { svg, bottom }: under bottom the sky is free. ----------
 * Fixed seats. If a line breaks in two, what follows moves down by one line; "Getting closer" is the first to go. Nothing is ever cut. */
function words(p,W){const w=p.words,a=w.a,o={a,al:1},cap=.71;let s='',dy=0,y;
 const put=(lines,z,x,y0,q={})=>{lines.forEach((l,i)=>s+=text(l,x,y0+i*z*1.03,z,{...o,...q}));return(lines.length-1)*z*1.03};
 // no side to stand on: the thing gets a seat of its own. Upright between name and distance, sideways in front of the name
 const beside=W.pic&&a==='start',nx=beside?w.x+w.pic+12:w.x,nm=fit(W.name||'',w.name[1],(beside?w.max:w.wide||w.max)-(beside?w.pic+12:0),{min:W.min||w.name[2]});let ny=w.name[0];
 if(W.name){if(beside){if(nm.l.length>1){nm.s=Math.min(nm.s,w.name[2]);ny=w.name[0]-nm.s*.36}s+=pic(W.pic,w.x+w.pic/2,w.name[0]-nm.s*.02-(nm.l.length>1?0:nm.s*.2),w.pic,{c:W.c==='mute'?'bone-2':'sun-text'})}dy=put(nm.l,nm.s,nx,ny);if(beside)dy=0}
 if(W.pic&&!beside){s+=pic(W.pic,w.x+w.pic*.03,w.name[0]+dy+16+w.pic/2,w.pic,{c:'sun-text'});dy+=w.pic+(p.dig>80?4:2)}
 y=w.num[0]+dy+(beside&&p.h<400?5:0);
 if(W.ring){const[cy,rx,ry,z]=w.ring;s=eclipse(a==='middle'?w.x:w.x+rx+8,cy+dy,rx,ry,W.ring,z,W.ringform)+s;y=cy+dy+ry-4;dy=y-w.num[0]+(p.dig>80?6:2)}
 if(W.num){const S=W.set||(W.num.length>4?NARROW:HEAVY),gap=S===LIGHT?.15:.115,u=W.unit??'ft',til=W.num[0]==='~',wd=h=>{const n=num(W.num,{h,set:S,gap}).w,us=w.unit*(h/w.num[1])**.5;return{n,us,all:n+(u?9+tw(u,us):0)}};
  const comma=W.num.includes(',');let h=(W.h||w.num[1])*(W.pic&&!beside?.94:1)*(comma?.95:1),m=wd(h);if(m.all>w.max){h*=w.max/m.all*.995;for(let i=0;i<4&&wd(h).all>w.max;i++)h*=.985;m=wd(h)}
  // the figures alone are centred on the seat; ~ and unit hang outside, unless they would leave their column
  const tl=til?(S.adv['~']*h/100+gap*h*.8):0,L=a==='middle'?w.x-w.max/2:w.x;let x=a==='middle'?w.x-(m.n-tl)/2-tl:w.x;if(a==='middle'){if(x<L)x=L;if(x+m.all>L+w.max)x=L+w.max-m.all}
  const c=W.c==='mute'?'bone-2':W.c||'heat',yy=y-(comma?h*.07:0)-(w.num[1]-h>14&&!W.pic?(w.num[1]-h)*.35:0),q=num(W.num,{h,set:S,gap,x,y:yy,fill:c==='heat'?['heat-1','heat-2',8]:0});
  s+=`<g data-num="${c==='heat'?'heat-2':c}"${c==='heat'?'':` fill="${v(c)}"`} role="img" aria-label="${W.num.replace('~','about ')} ${u==='ft'?'feet':u}">${q.svg}</g>`+(u?text(u,q.x0+q.w+9,yy,m.us,{al:1,c:c==='heat'?'sun-text':c}):'')}
 if(W.hero)s+=W.hero(w,p,dy);
 let bottom=y;if(!W.num&&!W.ring&&!W.hero)dy+=ny+w.where[1]*1.5-w.where[0]+(nm.l.length>1&&a==='start'?0:0);
 if(W.where){const q=fit(W.where,w.where[1],w.max,{min:w.where[2]});bottom=w.where[0]+dy;const add=put(q.l,q.s,w.x,bottom);bottom+=add;dy+=add;bottom+=q.s*.22;if(add&&p===PLACE.b)W={...W,trend:0}}
 const ty=w.trend[0]+dy;
 if(W.silent){s+=tagged('soundoff',W.silent,w.x,ty,w.trend[1],{a,w:600,max:w.max});bottom=ty+6}
 else if(W.trend&&(a==='middle'||ty<p.Y-6)){s+=text(W.trend,w.x,ty,w.trend[1],{a,w:500,c:'bone-2'});bottom=ty+6}
 return{svg:s,bottom}}
// a band name (R8) in the light of a distance
const band=(t,x,y,s)=>{const id=ID('b');return`<text id="${id}t" x="${x}" y="${y}" font-size="${s}" font-weight="700" fill="${v('heat-2')}" data-alert>${t}</text><defs>${linv(id,y-s*.7,y,[[0,'heat-1'],[1,'heat-2']])}<clipPath id="${id}c"><use href="#${id}t"/></clipPath></defs><rect x="${x-10}" y="${y-s}" width="${s*2}" height="${s*1.3}" fill="url(#${id})" clip-path="url(#${id}c)" pointer-events="none"/>`};
// a sign and a word in one line
function tagged(k,t,x,y,s,{a='middle',w=600,c='bone',ic=c,gap=9,max=999,k:big=1.3,mode}={}){for(;s*big+gap+tw(t,s,w)>max&&s>12;)s-=.5;const iw=s*big,W=iw+gap+tw(t,s,w),x0=a==='middle'?x-W/2:x;return pic(k,x0+iw/2,y-s*.35,f1(iw),{c:ic,mode:mode||(iw<40&&small(k)?'solid24':'solid')})+text(t,x0+iw+gap,y,s,{w,c})}

/* ---------- the second message: a second alert, or a lost source. ----------
 * It always stands in the free half: under the line while the leader is ahead, beside or unknown, over it while the leader is behind you. So it can never lie on a light. */
const freeY=(p,S,bottom)=>S&&!S.up&&S.z!=='beside'?Math.max(p.band.above[0],p.w>p.h?0:bottom+34):p.band.below[0];
// sideways the free half is low: the more lines, the higher they begin
const lift=(p,B,y,more)=>{const b=p.band,t=B?.text;if(!t||p.w<p.h||y!==b.below[0])return y;const two=b.min?tw(t,b.min)>b.one:tw(t,b.s)>b.w;return Math.min(y,p.h-9-(more?b.below[1]:0)-(two?b.below[1]*.92:0))};
function second(p,B,drawn,y,more){const b=p.band,o={a:'middle'},t=B.text,full=!drawn&&B.kind;let s='',z=b.s,x=p.state[0];if(b.min)x=Math.min(x,p.w-14-tw(t,b.min)/2);
 const one=()=>tw(t,z)+(full?z*1.5+8:0);if(b.min&&!full&&tw(t,b.min)<=b.one)z=Math.min(z,Math.floor(z*b.one/tw(t,z)*10)/10);else if(one()>b.w){const l=halves(t.replace(', ',',\u0001 ').replace('\u0001',''),z);if(l.length>1&&b.s>18){const st=b.below[1]*.92,iw=full?z*1.8:0,x0=x-(iw+(full?9:0)+Math.max(...l.map(q=>tw(q,z))))/2;if(full)s+=pic(B.kind,x0+iw/2,y+st/2-z*.36,iw,{c:'bone',mode:iw<56&&small(B.kind)?'solid24':'solid'});l.forEach((q,i)=>s+=full?text(q,x0+iw+9,y+i*st,z):text(q,x,y+i*st,z,o));y+=st}}
 if(!s)s=full?tagged(B.kind,t,x,y,z,{k:1.5,gap:8}):text(t,x,y,z,o);
 return s+(more?text(more,x,y+b.below[1],z,{...o,w:500,c:'bone-2'}):'')}
function loss(p,O,y){const[x,a,,z]=p.state,q=p.w>p.h?26:z,f=fit(O.title,q*1.2,p.band.w-50,{min:24}),t=O.text&&fit(O.text,q*.93,p.band.w-8,{min:22,w:500});let s=tagged(O.icon,f.l[0],x,y,f.s,{ic:'cold',gap:11,c:'bone-cold'});
 if(t)t.l.forEach((l,i)=>s+=text(l,x,y+f.s*1.12+i*t.s*1.06,t.s,{a,c:'cold',w:500}));return s}

/* ---------- keys. Every key is a small horizon: its picture stands on a short piece of the line, its word hangs under it. ----------
 * Places never change: Stop, Mute all, Mute this, Menu. In calm the third place is empty: there is nothing to mute.
 * The picture shows how it is now, the word says what a touch does. A word that is too long for its place breaks in two, then gets smaller. It never touches its neighbour. */
const KEY={stop:['stop','Stop'],all:['sound','Mute all'],alloff:['soundoff','Unmute all'],this:['bell','Mute this'],thisoff:['muteone','Unmute'],menu:['menu','Menu']};
const FEET={stop:42,sound:39.1,soundoff:39.1,bell:45.1,muteone:45.1,menu:40.4,map:43,logs:44,setup:45,live:43};
/* The Drive tab carries the live state: off = a hollow h. listening = the h full of light on a lit line. alert = the thing that is heard. cannot hear = its line is broken. */
const live=(k,w,ly,ic)=>{const L=(c,t,d=`M${w/2-28} ${ly}h56`)=>`<path d="${d}" stroke="${v(c)}" stroke-width="${t}" fill="none"/>`;
 if(k==='off')return L('key-line',2.5)+`<g transform="translate(${f1(w/2-21)} ${ly-42}) scale(1.75)">${G.off}</g>`;
 if(k==='listening')return`<g transform="translate(${f1(w/2-21)} ${ly-42}) scale(1.75)">${G.lit}</g>`+L('line',4);
 if(k==='deaf')return L('cold',4,`M${w/2-28} ${ly}h17q5 0 5 9M${w/2+28} ${ly}h-15q-5 0 -5 7`)+`<g transform="translate(${f1(w/2-21)} ${ly-44}) scale(1.75)">${G.off}</g>`;
 return L('line',4)+pic(k,w/2,ly-4-ic*.4375,ic,{c:'sun-text',mode:'solid24'})};
function keys(p,list){const K=p.keys,ic=K.icon,ly=K.line-K.y;return list.map((k,i)=>{const x=K.x[i],w=K.ws?.[i]||K.w,on=k&&(k==='alloff'||k==='thisoff'||(Array.isArray(k)&&k[2])),L=`<path d="M${w/2-28} ${ly}h56" stroke="${v(on?'bone':'key-line')}" stroke-width="2.5"/>`;
  if(!k)return'';
  const[g,t]=Array.isArray(k)?k:KEY[k],pitch=(K.x[1]-K.x[0]||w)-5,lf=g.startsWith('live:'),f=FEET[g]??44,iy=ly-4-f*ic/48;
  let z=K.label,lines=K.two&&t.includes(' ')||tw(t,z)*.92>pitch&&t.includes(' ')?t.split(' '):[t];z=Math.min(z,...lines.map(l=>z*pitch/tw(l,z)));
  return`<button class="key${on?' on':''}" data-touch="${t}" aria-label="${t}" style="left:${x}px;top:${K.y}px;width:${w}px;height:${K.h}px"><svg width="${w}" height="${K.h}" overflow="visible">${lf?live(g.slice(5),w,ly,ic):L+`<g transform="translate(${f1(w/2-ic/2)} ${f1(iy)}) scale(${f1(ic/48*1000)/1000})">${g==='bell'?BELL:X[g]?X[g]:g==='stop'?`<g class="stop">${HK.glyph('stop')}</g><rect class="stop-n" x="8.5" y="8.5" width="31" height="31" rx="3.5"/>`:HK.glyph(g)}</g>`}${lines.map((q,j)=>`<text x="${w/2}" y="${f1(ly+K.label*1.12+j*z*1.02+3)}" font-size="${f1(z)}" font-weight="600" text-anchor="middle" fill="currentColor">${q}</text>`).join('')}</svg></button>`}).join('')}
const K0=['stop','all',null,'menu'],K1=['stop','all','this','menu'];

// the road, under the state. Up to 26 characters in one line, longer names in two smaller ones, never cut
const road=(p,t)=>{const[x,a,y]=p.state,big=t.length<=26,q=big?[t]:halves(t),s=big?26:22;return q.map((l,i)=>text(l,x,y+(big?34:25)+i*23,s,{a,w:500,c:'bone-2'})).join('')};
/* ---------- a whole driving screen ----------
 * at      p | l | s | q | b                     speed '63'                    calm 1 (0.5: the dawn comes back after an alert)    state, road
 * alert   { deg, sector, kind, lit }  or { side:'unknown' }                    words { name, num, unit, where, trend, silent, ring: kind, pic: kind, c }
 * second  { deg, sector, kind, text, lit }       more '+3 more'                loss { icon, title, text }                          area 1 */
function screen(o){const p=PLACE[o.at||'p'],K=o.wake||{};let s='';
 const W=o.words?words(p,K.ring?{...o.words,ringform:K.ring}:o.words):null,A=o.alert,un=A?.side==='unknown',S=A&&!un&&A.deg!=null?source(p,{...A,speed:o.speed}):null,behind=S&&!S.up&&S.z!=='beside';
 const B=o.second,T=B&&B.deg!=null?source(p,{...B,speed:o.speed,small:1}):null,y0=o.by||lift(p,B,freeY(p,S,W?W.bottom:0),o.more),z2=p.band.s*.78,
  // the small light is drawn only where it touches neither the first one nor its own words. Else its picture stands in the words
  dt=T&&!clash(S,T)&&!(un&&T.z==='beside')&&!(T.up?T.z!=='beside'&&behind&&T.y-T.r<y0+(o.more?p.band.below[1]:0)+6:T.y+(T.r||T.pic[2]*.6)+3>y0-z2&&!p.wide);
 s+=sky(p,o.sky||(o.area?{warm:0,cold:.4}:o.calm?{warm:o.calm,cold:o.calm<1?.9:1}:{warm:0,cold:.62}));
 const st=K.strata??o.calm;if(st)s+=strata(p,st)+shine(p,p.light,st);
 // the glow round a light, in the air and on the road
 for(const[q,f]of[[dt&&T,B],[S,A]]){if(!q)continue;const L=f.lit||'full',k=({full:1,low:.35}[L]||0)*(q.hill?.5:1),g=f===A?K.h??1:1;if(!k||!g)continue;const id=ID('w'),y=q.y;
  if(q.y<p.Y+q.r*.5||q.up)s+=`<defs>${rad(id,q.x,y,p.w>p.h?Math.min(210,q.x-p.box[0]+70):210,180,[[0,'sun-3',.50*k*g],[.4,'sun-3',.19*k*g],[1,'sun-3',0]])}</defs><rect width="${p.w}" height="${p.Y}" fill="url(#${id})" class="glow"/>`;s+=shine(p,q.x,k*g*(q.y<p.Y-90?.6:1))}
 if(o.area)s+=far(p);if(un)s+=both(p,{speed:o.speed,lit:A.lit,h:K.h,g:K.g});
 const q0=f=>({...f,h:f===A?K.h:1,g:f===A?K.g:1}),X=S?S.x:null,quiet=A&&['mute','weak'].includes(A.lit);
 // a lost source snaps the line. While something is heard it snaps only on the side away from it
 const ln=()=>o.torn?torn(p,o.torn)+(o.torn.left===0||o.torn.right===0?`<path d="M${f1(p.x+(o.torn.right===0?-1:1)*p.dig*.42)} ${p.Y}H${o.torn.right===0?p.w+4:-4}" stroke="${v('line-2')}" stroke-width="4.5"/>`:''):o.noline?'':line(p,o.line||(o.calm?{rest:o.rest}:un?{edges:1,w0:3.4,w1:4.6}:X==null?{even:1,w0:4.2}:{cx:X,w0:3.4,w1:6,s:p.w*.3,dim:quiet}));
 // the soft light of a side, then the line, then the second light, then the leader: the line never cuts a light that has an edge, nor the thing in it
 const paint=(q,f,wing)=>!q?'':q.wing?(wing?draw(p,q,f,o.speed):ink(q,f,LIT[f.lit||'full'])):wing?'':draw(p,q,f,o.speed),pair=[[dt&&T,{lit:'low',...B,h:1}],[S,q0(A||{})]];
 s+=pair.map(([q,f])=>paint(q,f,1)).join('')+ln()+pair.map(([q,f])=>paint(q,f)).join('');
 s+=speed(p,o.speed,{c:o.sc||(o.words?'bone-2':'bone')});
 if(o.state)s+=text(o.state,p.state[0],p.state[2],p.state[3],{a:p.state[1],w:500});
 if(o.road)s+=road(p,o.road);
 if(W)s+=W.svg;
 const y=y0;if(B)s+=second(p,B,dt,y,o.more);if(o.loss)s+=loss(p,o.loss,o.words?(behind?y:p.band.below[0]-(p.w>p.h?14:12)):p.w>p.h?p.state[2]+4:p.state[2]+({p:36,q:26}[o.at||'p']||0));
 if(o.over)s+=o.over(p);
 return`<svg class="hz"${o.say?` role="img" aria-label="${o.say}"`:''} width="${p.w}" height="${p.h}" viewBox="0 0 ${p.w} ${p.h}">${s}</svg>`+(o.keys===0?'':keys(p,o.keys||(o.words?K1:K0)))+(o.html||'')}
/* ---------- the live state in one colour, 24 grid. Drive tab, notification, tile, widget, mini HUD, map marks. ----------
 * h = the h of the app icon. off: the h alone. listening: the h written by the line. The rest is the driving screen in small. */
/* The mark. The line itself writes the h: it runs in from the left, stands up, arches over a light and runs on. 512 grid. */
const MARK={body:(L=-4,R=516,T=374,B=402)=>`M${L} ${T}H128C142 ${T} 150 ${T-8} 150.500 ${T-22}L153 206C153.500 160 151 124 146 98L208 84C205 126 204 170 204 214C222 188 252 172 284 172C340 172 368 210 367 268L364.500 ${T-22}C365 ${T-8} 373 ${T} 387 ${T}H${R}V${B}H310L313 268C313 234 298 216 271 216C243 216 218 236 206 262L208 ${B}H${L}Z`,
 alone:'M146 402C151 340 153 280 153 206C153.500 160 151 124 146 98L208 84C205 126 204 170 204 214C222 188 252 172 284 172C340 172 368 210 367 268C366 320 366 360 370 402H308C312 360 313 310 313 268C313 234 298 216 271 216C243 216 218 236 206 262C206 310 207 360 212 402Z',
 door:'M196 402V262C216 226 246 206 272 206C304 206 323 234 323 268V402Z',
 sun:[259,325.500,46.500],
 lab:['M0 0H19V83H58V100H0Z','M98 0H121L156 100H135.500L128 77H91L83.500 100H63ZM109.500 20L96 61H123Z','M172 0H207C227 0 238 9 238 25C238 36 232 44 222 47C235 50 242 59 242 71C242 90 229 100 207 100H172ZM191 16V41H205C214 41 219 36 219 28.500C219 20 214 16 205 16ZM191 56V84H206C217 84 222.500 79 222.500 70C222.500 61 217 56 206 56Z']};
// the road in front of the mark: it narrows to the foot of the sun. y: where it ends
const ROAD=y=>{const d=y-374;return`M${259-24} 374H${259+24}L${f1(259+24+d*.70)} ${y}H${f1(259-24-d*.70)}Z`},DASH='M256.500 392H261.500L263 414H255ZM253.500 434H264.500L268.500 482H249.500Z';
// the drawing of the icon. L, R: where the line ends (the icon: outside it; the first page: outside the screen)
function mark(id,{lab=0,L=-4,R=516}={}){const Y=374,B=402,W=R-L,[x,y,r]=MARK.sun;
 return`<defs><clipPath id="${id}k"><path d="${MARK.door}"/></clipPath>${rad(id+'a',x,y,r*2.3,r*2.3,[[0,'sun-2',.9],[.43,'sun-2',.85],[.52,'sun-5',.6],[1,'sun-3',.1]])}${linv(id+'g',y-r,y+r,[[0,'sun-2'],[.52,'sun-1'],[1,'sun-1']])}${linh(id+'l',L,R,[[0,'line-2'],[(100-L)/W,'line'],[(146-L)/W,'bone'],[(372-L)/W,'bone'],[(418-L)/W,'line'],[1,'line-2']])}</defs><rect x="190" y="200" width="140" height="${Y-200}" fill="url(#${id}a)" clip-path="url(#${id}k)"/><circle cx="${x}" cy="${y}" r="${r}" fill="url(#${id}g)"/><path d="${MARK.body(L,R)}" fill="url(#${id}l)"/>`
  +(lab?`<g transform="translate(${f1(259-121*.54)} 427) scale(.54)" fill="${v('bone')}">${MARK.lab.map(d=>`<path fill-rule="evenodd" d="${d}"/>`).join('')}</g>`:'')}
function icon512(id,{lab=0}={}){const Y=374,B=402;
 return`<defs>${rad(id+'a',258,Y,430,350,[[0,'sky-1',1],[.45,'sky-1',.75],[1,'sky-1',.1]])}${rad(id+'b',258,Y,400,218,[[0,'sky-2',1],[.4,'sky-2',.72],[.75,'sky-2',.22],[1,'sky-2',0]])}${rad(id+'c',258,Y,380,104,[[0,'sky-3',1],[.4,'sky-3',.8],[.75,'sky-3',.25],[1,'sky-3',0]])}${rad(id+'d',258,Y,360,34,[[0,'sky-4',1],[.45,'sky-4',.7],[1,'sky-4',0]])}${rad(id+'s',258,B,230,100,[[0,'sun-3',.8],[.35,'sun-3',.35],[1,'sun-3',0]])}${linv(id+'r',Y,508,[[0,'sun-1'],[.26,'sun-2',.85],[.6,'sun-5',.6],[1,'sun-3',.25]])}</defs><rect width="512" height="512" fill="${v('ground')}"/>`
  +['a','b','c','d'].map(q=>`<rect width="512" height="${Y+4}" fill="url(#${id}${q})"/>`).join('')
  +`<rect y="${Y}" width="512" height="${512-Y}" fill="${v('ground')}"/><rect y="${Y}" width="512" height="${512-Y}" fill="url(#${id}s)"/><path d="${ROAD(512)}" fill="url(#${id}r)"${lab?' opacity=".4"':''}/>${lab?'':`<path d="${DASH}" fill="${v('ground')}"/>`}`+mark(id+'m',{lab})}
const icon=(z,{lab,r=.22}={})=>`<svg viewBox="0 0 512 512" width="${z}" height="${z}" style="display:block;border-radius:${f1(r*z)}px" aria-hidden="true">${icon512(ID('m'),{lab})}</svg>`;
const m24=(d,k=.0605,y=21.6)=>`<path transform="translate(${f1((12-259*k)*100)/100} ${f1((y-402*k)*100)/100}) scale(${k})" d="${d}" fill="currentColor"/>`;
const Hp='M80 34L175 26C169 76 167 110 167 150V185H173C190 163 217 143 247 143C296 143 326 176 326 235C325 255 324 270 324 290C324 330 326 370 330 400H245C248 365 249 335 249 300V262C249 228 240 211 216 211C201 211 183 223 167 243V310C167 345 169 375 173 400H86C90 370 92 335 92 300V155C92 110 88 72 80 34Z';
const h24=(h,x,y)=>`<path transform="translate(${f1(x-205*h/374)} ${f1(y-400*h/374)}) scale(${f1(h/374*10000)/10000})" d="${Hp}" fill="currentColor"/>`;
const L24=(y,a=.3,b=23.7,w=2.6)=>`<path d="M${a} ${y}H${b}" stroke="currentColor" stroke-width="${w}"/>`,F24=(d,o=1)=>`<path d="${d}Z" fill="currentColor"${o<1?` fill-opacity="${o}"`:''}/>`,S24=(d,w=2.6)=>`<path d="${d}" fill="none" stroke="currentColor" stroke-width="${w}"/>`;
const sun24=`<circle cx="12" cy="17.050" r="2.600"`;
const G={off:'<path d="M5.4 2.600h4.300v6.300c1-1.100 2.300-1.700 3.900-1.700 3.400 0 5.400 2.200 5.400 5.800v8.200h-4.300v-7.500c0-1.800-.8-2.800-2.300-2.800-1.600 0-2.700 1.200-2.700 3v7.300H5.400Z" fill="none" stroke="currentColor" stroke-width="1.700" stroke-linejoin="round"/>',
 lit:sun24+` fill="${v('sun-1')}"/>`+m24(MARK.alone),listening:sun24+` fill="currentColor"/>`+m24(MARK.body(52,466,356)),
 point:'<circle cx="12" cy="9.500" r="7.200" fill="currentColor"/>'+L24(21,.3,23.7,3),behindpoint:'<circle cx="12" cy="14.500" r="7.200" fill="currentColor"/>'+L24(3,.3,23.7,3),
 ...Object.fromEntries([['pointr',17.6,9.8],['pointl',6.4,9.8],['behindr',17.6,14.2],['behindl',6.4,14.2]].map(([k,x,y])=>[k,`<circle cx="${x}" cy="${y}" r="6.100" fill="currentColor"/>`+L24(y<12?21:3,.3,23.7,3)])),
 ...Object.fromEntries([['sectorr',15.900],['sectorl',8.100]].map(([k,x])=>[k,F24(`M${x-7.8} 17.300A7.800 9.800 0 0 1 ${x+7.8} 17.300`)+L24(21.4,.3,23.7,3)])),
 // a sun you do not see whole: half of it behind the line
 sector:F24('M2.200 17.300A9.800 9.800 0 0 1 21.800 17.300')+L24(21.4,.3,23.7,3),behind:F24('M2.200 6.700A9.800 9.800 0 0 0 21.800 6.700')+L24(2.6,.3,23.7,3),
 beside:F24('M0 3.500A7.200 8.500 0 0 1 0 20.500')+F24('M24 3.500A7.200 8.500 0 0 0 24 20.500')+'<circle cx="12" cy="12" r="2.200" fill="currentColor"/>',
 unknown:'<circle cx="12" cy="12" r="9.300" fill="none" stroke="currentColor" stroke-width="3.200"/><circle cx="12" cy="12" r="2.200" fill="currentColor"/>',
 area:'<rect x="1.500" y="1.500" width="21" height="21" rx="6" fill="none" stroke="currentColor" stroke-width="3"/><path d="M6.500 12h11" stroke="currentColor" stroke-width="2.600"/>',
 deaf:S24('M0 8.500H5C8 8.500 8.800 11 8.800 18.500M24 8.500H19C16 8.500 15.200 10.500 15.200 14.500',3.6)};
const glyph=(k,size=24)=>`<svg viewBox="0 0 24 24" width="${size}" height="${size}" style="display:block" aria-hidden="true">${G[k]}</svg>`;

/* Not listening: the h of the icon stands on the horizon with its light out. Start lights it: the light fills the arch, runs out along the line, and you are at the calm screen. One drawing, one line, one place.
 * on: 0 out, 1 lit (parked, just started) */
const asleep=(p,{k=.8,on=0}={})=>{const id=ID('z'),Y=p.Y+3,x=p.x-259*k,y=Y-402*k,L=-x/k-6,R=(p.w-x)/k+6,W=R-L;
 return`<defs>${linv(id+'h',84,402,[[0,'off-1'],[1,'off-2']])}${linv(id+'d',206,402,[[0,'sky-1',.15],[1,'sky-1',.75]])}${linv(id+'m',279,372,[[0,'sky-2'],[1,'sky-1']])}${linh(id+'l',L,R,[[0,'bone-3',.5],[(120-L)/W,'bone-3'],[(400-L)/W,'bone-3'],[1,'bone-3',.5]])}${linv(id+'r',84,402,[[0,'bone'],[.45,'bone-2'],[1,'bone-3']])}${rad(id+'g',259,402,150,40,[[0,'sky-2',.35],[1,'sky-2',0]])}</defs><g transform="translate(${f1(x)} ${f1(y)}) scale(${k})"><path d="${MARK.door}" fill="url(#${id}d)"/><circle cx="${MARK.sun[0]}" cy="${MARK.sun[1]}" r="${MARK.sun[2]-1.5}" fill="url(#${id}m)"/><path d="M${f1(L)} 398H${f1(R)}V402H${f1(L)}Z" fill="url(#${id}l)"/><defs><clipPath id="${id}c"><rect x="0" y="0" width="512" height="399"/></clipPath></defs><path clip-path="url(#${id}c)" d="${MARK.alone}" fill="url(#${id}h)" stroke="url(#${id}r)" stroke-width="${f1(2.6/k)}" stroke-linejoin="round"/><rect x="100" y="402" width="320" height="42" fill="url(#${id}g)"/></g>`};

/* ---------- the wake. A pure function of the time since the alert fired. ----------
 * 0          calm: the light lies under the horizon, at rest under you.
 * first      Everything you must read is there at once, in its final place and at full strength: words, distance, picture (in light), keys.
 * 0-130      The light runs along the line: its hot core slides from under you to the place of the source.
 * 110-400    There the sun comes up over the line, goes round your number to its place and stops behind the picture. Where it lies behind the picture, the picture is a silhouette.
 *            Two baked skies lie on top of each other, dawn and night. Neither moves; the dawn fades out over the night within 330 ms.
 * 400-3400   The light breathes three times at 1 Hz. The disc stays solid and still: only the air round it goes to 60 % and comes back. Picture and words stay still.
 * 3400       Still. */
function wake(ms,al,calmScreen){
 if(ms<=0)return screen(calmScreen);
 const p=PLACE[al.at||'p'],A=al.alert,mix=(a,b,t)=>a+(b-a)*t,cl=t=>Math.max(0,Math.min(1,t)),un=A?.side==='unknown',S=A&&!un?source(p,{...A,speed:al.speed}):null,x1=S?S.x:p.x;
 const run=cl(ms/130),slide=run*run*(3-2*run),u=cl((ms-110)/290)-1,h=ms>=400?1:Math.max(0,1+1.7*u**3+.7*u*u),gone=cl(ms/330),g=ms<=400||ms>=3400?1:.5+.5*Math.cos((ms-400)*Math.PI/500),glow=.6+.4*g;
 const cx=mix(p.light,x1,slide),hot=ms>=400?0:Math.min(1,.35+ms/60)*(1-Math.max(0,h)**2*.95);
 return screen({...al,sky:{warm:1-gone,cold:mix(1,.62,gone)},wake:{h,g:glow,strata:1-gone,ring:al.words.ring?{h,g:glow}:null},line:ms>=400?undefined:{cx,hot,s:p.w*mix(.34,.3,slide),w0:mix(2.8,3.4,gone),w1:mix(5.8,6,gone)}})}

/* ---------- the small windows: floating window and widget. ----------
 * The driving screen in small, across the whole window: you are the notch in the middle of the line, ahead stands over it, ahead right in the right quarter, beside you at the edge on the line, behind under it.
 * lean: how far out, as a share of the way from the middle to the edge */
const lean=a=>{const z=zone(a);return z==='ahead'?a/22.5*.2:z==='front'?.68+.14*(a-22.5)/45:z==='beside'?1:z==='rear'?.2+.32*(157.5-a)/45:(180-a)/22.5*.2};
function tiny(w,Y,{deg=0,sector,side:sd,kind,lit='full',r=17,z=26,H=Y,free=w}={}){const p={w,h:9999,Y,x:w/2,box:[0,w]},{a,e}=turn(deg),zn=zone(a),up=a<=90,u=up?1:-1,m=w/2;
 if(sd==='unknown')return[4,w-4].map((x,i)=>{const id=ID('tu'),q=H*.82;return`<defs>${rad(id,x,Y,w*.17,q,[[0,'sun-1'],[.32,'sun-1',.95],[.55,'sun-2',.8],[.8,'sun-5',.3],[1,'sun-3',0]])}</defs><rect y="${f1(Y-q)}" width="${w}" height="${f1(2*q)}" fill="url(#${id})"/>`}).join('');
 if(sector){const mid=zn==='ahead'||zn==='behind',x=mid?m:m+e*w*.26,L=w*(mid?.34:.24);return hill(p,{hill:1,e,up,x,y:Y,L,S:0,rx:w*(mid?.36:.27),ry:H*1.02,pic:[x,Y-u*(1.5+z*.4375+(up?0:LIT[lit].fill?2:5)),z]},{kind,lit})}
 const x=Math.min(m+e*(m-r-4)*lean(a),up||zn==='beside'?w:free-r),y=zn==='beside'?Y+(a-90)/22.5*3:Y-u*(r+2);
 return sun(p,{sun:1,up,x,y,r,pic:[x,y,z]},{kind,lit})}
/* ---------- first run, page 1. Every word as in FirstRunScreen.kt. ----------
 * The key stands on its own ground under a horizon of its own; the words go down behind that line when they scroll. On a small screen or with large type the picture gets smaller, never the words. fs: font scale of the words */
function first({w=412,h=915,fs=1}={}){const i1=ID('fr'),big=h>800&&fs===1,flat=h<=400,k=big?.66:.38,Y=big?250:152,bh=flat?76:102,B=h-bh,S=402*k,ox=w/2-258*k,oy=Y-374*k,Gy=oy+S,p={w,h,Y,x:w/2,light:w/2},x=q=>f1(ox+q*k),lh=big?22.4:16.5*fs*1.36,down=big?262:150,q={w,Y:0,light:w/2};
 return`<div class="scroll" style="height:${B}px"><svg class="hz" aria-hidden="true" width="${w}" height="${B}">${sky(p)}${strata(p,.9)}
 <defs>${rad(i1+'1',w/2,Gy,300*k/.66,170*k/.66,[[0,'sun-3',.8],[.35,'sun-3',.3],[1,'sun-3',0]])}${linv(i1+'2',Y,Gy+down,[[0,'sun-1'],[.075,'sun-2',.7],[.12,'sun-5',.36],[.22,'sun-3',.28],[.6,'sun-3',.15],[1,'sun-3',0]])}</defs><rect y="${f1(Gy)}" width="${w}" height="190" fill="url(#${i1}1)"/><rect y="${Y}" width="${w}" height="${f1(Gy-Y)}" fill="${v('ground')}"/><path d="M${x(235)} ${Y}H${x(283)}L${f1(w/2+down*.62)} ${f1(Gy+down)}H${f1(w/2-down*.62)}Z" fill="url(#${i1}2)"/>
 <g transform="translate(${f1(ox)} ${f1(oy)}) scale(${k})">${mark(i1+'3',{L:-ox/k-8,R:(w-ox)/k+8})}</g></svg>
 <div class="read" style="top:${f1(Gy+18)}px;font-size:${16.5*fs}px;line-height:${f1(lh)}px" data-bg="#2c1411"><h1 style="font-size:${Math.min(40,33*fs)}px">Welcome to Harkway</h1><p>Harkway helps you stay aware of traffic enforcement while you drive. It listens for radio signals given off by patrol-car equipment and license-plate cameras, and can add police aircraft and crowd reports.</p>
 <h2>Drive first</h2><p>Set it up while parked. Let it speak, and keep your eyes on the road.</p><h2>Obey the law</h2><p>Follow every traffic law and speed limit. Rules about driving aids differ from place to place, so check yours. Never use this app to find, follow or get in the way of police officers.</p>
 <h2>It will be wrong sometimes</h2><p>It misses vehicles that give off no signal, and it can mistake a bus, tow truck or business for a patrol car. No alert does not mean no police.</p></div></div>
 <div class="ground" style="top:${B}px;height:${bh}px"><svg width="${w}" height="8" style="position:absolute;top:-4px;left:0" viewBox="0 -4 ${w} 8" aria-hidden="true">${line(q,{w0:2.6,w1:5})}</svg><button class="agree" data-touch="I UNDERSTAND" style="font-size:${Math.min(28,19*fs)}px${flat?';top:9px;height:50px':''}">I UNDERSTAND</button></div>`}
/* One small window. mini 1: the floating window (our figures and face). mini 0: the widget (Roboto, a system limit).
 * calm | off | { deg, sector, kind, side, ring, lit, name, num, unit, where }        key [sign, word]: in the lower right corner, the same place in every state and size; the word only where it is given
 * Y: the line, [ahead, behind]. Ahead and beside: light in the sky, words in the ground. Behind: the other way round. Direction unknown: no line at all, a ring as high as the window. */
function pane({w=200,h=90,Y:[Yu,Yd]=[38,54],mini=1,calm,off,deg=0,sector,kind,side,ring,lit='full',name,num:n,unit='ft',where,key,z:[r,z,zn,zt]=[16.5,25,21,19]}){
 const m=w/2,id=ID('pn'),pd=w<150?10:12,mute=lit==='mute',{a,e}=turn(deg),un=side==='unknown',behind=!un&&!ring&&!calm&&!off&&zone(a)!=='beside'&&a>90,Y=behind?Yd:Yu,c=mute?'bone-2':'sun-text',base=h-(mini?6.5:12),
  T=(t,x,y,s,o={})=>mini?text(t,x,y,s,{w:600,al:1,...o}):`<text x="${f1(x)}" y="${f1(y)}" font-size="${s}" font-weight="${o.w||500}" fill="${v(o.c||'bone')}" text-anchor="${o.a||'start'}">${t}</text>`,
  K=ring?[]:[['sky-1',1.05,1.35,calm?1:.8],['sky-2',.9,.8,calm?1:off?.45:.2],['sky-3',.85,.38,calm?1:0],['sky-4',.75,.1,calm?1:0]];
 let s=`<rect width="${w}" height="${h}" fill="${v('ground')}"/>`+K.map(([c,x,y,o],i)=>o?`<defs>${rad(id+i,m,Y,w*x*.8,Y*y,[[0,c,o],[.4,c,o*.6],[1,c,0]])}</defs><rect width="${w}" height="${Y}" fill="url(#${id}${i})"/>`:'').join('');
 // the line, brightest at the light, with you in its middle
 const you=`<path d="M${m-8.5} ${Y}h17" stroke="${v('ground')}" stroke-width="5"/><path d="M${m-3} ${Y}h6" stroke="${v('bone')}" stroke-width="5.500" stroke-linecap="round"/>`,
  ln=(hot,x)=>(hot?`<defs>${linh(id+'l',x-w*.6,x+w*.6,[[0,'line-2'],[.5,'line'],[1,'line-2']])}</defs>`:'')+`<path d="M0 ${Y}H${w}" stroke="${hot?`url(#${id}l)`:v('line-2')}" stroke-width="3.2"/>`;
 if(calm||off){const k=(Y-7)/318,x=pd+113*k;s+=(off?`<path d="M0 ${Y}H${w}" stroke="${v('bone-3')}" stroke-width="2.500"/>`:'')+`<g transform="translate(${f1(x-259*k)} ${f1(Y+1.4-402*k)}) scale(${f1(k*1000)/1000})">${off?`<path d="${MARK.alone}" fill="${v('off-1')}" stroke="${v('bone-2')}" stroke-width="${f1(2/k)}"/>`:mark(id+'m',{L:-(x/k)+250,R:(w-x)/k+268})}</g>`;
  const l=off&&w<150?['Not','listening']:[off?'Not listening':'Listening'];l.forEach((t,i)=>s+=T(t,pd,l.length>1?h-28+i*17:mini?h-10.5:w>=300?base:h-17,mini?24:w>200?21:l.length>1?15.5:18,{c:off?'bone-2':'bone'}))}
 else if(ring){const R=mini?27:w<150?25:w<300?27:34,x=w<150?m:mini?40:16+R*1.25,y=w<150?37:h/2,X=x+R+(mini?12:16),L=w<150?['Direction','unknown']:w>300?[name,'Direction unknown']:halves(name,zt),q=w<150?15:zt;
  s+=eclipse(x,y,R,R,ring,R*1.34,{lit});L.forEach((t,i)=>s+=T(t,w<150?pd:X,w<150?h-29+i*17:y+(i-.5)*q*1.16+q*.34-(mini?10:w<300?12:0),q))}
 else{const x=m+e*(m-r-4)*(sector?.6:lean(a)),L=tiny(w,Y,{deg,sector,side,kind,lit,r,z,H:Yu,free:w-pd-(mini?22:28)});
  s+=(un?L+ln(1,m)+pic(kind,m,Yu/2+1,z*1.15,{c,mode:'solid24'}):ln(!mute,x)+L)+you;
  // two lines of words: how far, what. In the smallest widget the second line is the place. At a light that stands on the line the distance makes room
  const lo=behind?Yd-(mini?6.5:12):base,hi=lo-(mini?19:zt*1.35),px=e<0&&zone(a)==='beside'&&!un&&!sector?2*r+10:pd,two=w<150&&where?where:name;
  if(n){if(mini){const S=n.length>4?NARROW:HEAVY,o={h:zn,set:S,gap:.13,fill:mute?0:['heat-1','heat-2',4],y:f1(hi)},q=num(n,{...o,x:un?m-(num(n,o).w+4+tw(unit,19))/2:px});s+=`<g${mute?` fill="${v('bone-2')}"`:''}>${q.svg}</g>`+text(unit,q.x0+q.w+4,f1(hi),19,{al:1,c})}else s+=T(n+' '+unit,un?m:px,hi,zn,{w:700,c,a:un?'middle':'start'})}
  if(two)s+=T(two,pd,n?lo:lo-8,zt);
  if(where&&!mini&&w>=150&&w<300){const f=x>=m;s+=T(where,f?pd:w-pd,behind?Yd+(h-Yd)*.42:Yu*.5,zt,{a:f?'start':'end'})}}
 if(key){const[g,t]=key,i=mini?27:26,f=FEET[g]??FOOTX[g]??44,on=g==='soundoff'||g==='muteone'||g==='start',col=on||!mini?'bone':'bone-2',tx=!mini&&w>=300&&t;s+=`<g style="color:${v(col)}" transform="translate(${f1(w-pd-(tx?tw(t,15)+5+i:mini?i:i))} ${f1(base+(mini?.5:2)-f*i/48)}) scale(${f1(i/48*1000)/1000})">${g==='bell'?BELL:HK.glyph(g)}</g>`+(tx?T(t,w-pd,base,15,{a:'end',c:col}):'')}
 return s}
/* ---------- the other surfaces ----------
 * A page is the driving screen with the horizon lowered to the tab bar: what you read is the sky, the keys are the ground. Rows go down behind the horizon when they scroll.
 * Everything in a row stands on its line, like the camera and like the keys. */
const PAGE={w:412,h:915,Y:778,x:206,dig:88,light:206,mph:[27,22],keys:PLACE.p.keys};
// more signs on the 48 grid of kit/icons.js, bars 4.8
const X={signal:'<path d="M24 17.500a5.200 5.200 0 0 1 2.400 9.800L30.500 45H17.500L21.600 27.300A5.200 5.200 0 0 1 24 17.500Z" fill="currentColor"/><path d="M14.800 32.500A13.500 13.500 0 0 1 14.800 13M33.200 32.500A13.500 13.500 0 0 0 33.200 13M7.800 39A23 23 0 0 1 7.800 6.500M40.200 39A23 23 0 0 0 40.200 6.500" fill="none" stroke="currentColor" stroke-width="4.800"/>',
 screen:'<path fill-rule="evenodd" fill="currentColor" d="M8 9H40Q45 9 45 14V40Q45 45 40 45H8Q3 45 3 40V14Q3 9 8 9ZM7.800 13.800V29H15A9 9 0 0 1 33 29H40.200V13.800Z"/>',
 share:'<path fill="currentColor" d="M24 3L36 15.500H26.400V32H21.600V15.500H12ZM4 24H8.800V40.200H39.200V24H44V41Q44 45 40 45H8Q4 45 4 41Z"/>',
 rules:'<path fill="currentColor" d="M3 11H14.500V6H19.300V20.800H14.500V15.800H3ZM23.500 11H45V15.800H23.500ZM3 33.200H27V28.200H31.800V43H27V38H3ZM36 33.200H45V38H36Z"/>',
 layers:'<path fill="currentColor" d="M24 4L45 16L24 28L3 16ZM8.500 22.200L24 31L39.500 22.200L45 25.300L24 37.300L3 25.300ZM8.500 31.200L24 40L39.500 31.200L45 34.300L24 46.300L3 34.300Z"/>',
 centre:'<path fill-rule="evenodd" fill="currentColor" d="M21.600 2H26.400V7.800A16.500 16.500 0 0 1 40.200 21.600H46V26.400H40.200A16.500 16.500 0 0 1 26.400 40.200V46H21.600V40.200A16.500 16.500 0 0 1 7.800 26.400H2V21.600H7.800A16.500 16.500 0 0 1 21.600 7.800ZM24 12.300A11.700 11.700 0 1 0 24 35.700A11.700 11.700 0 1 0 24 12.300ZM24 18.500A5.500 5.500 0 1 1 24 29.500A5.500 5.500 0 1 1 24 18.500Z"/>',
 notcamera:'<clipPath id="ncam"><path d="M0 0H48V29H10V48H0Z"/></clipPath><g clip-path="url(#ncam)">'+HK.glyph('camera','solid24')+'</g><path d="M21.500 31L35 44.500M35 31L21.500 44.500" stroke="currentColor" stroke-width="5.400"/>',
 mark:`<g transform="translate(-10.400 -7.800) scale(.1313)"><path d="${MARK.alone}" fill="currentColor"/></g>`};
const FOOTX={signal:45,screen:45,share:45,rules:43,mark:45,...FEET};
// any sign, its foot on (x, y), x its left edge
const sign=(g,x,y,z,c='bone-2',o='')=>{const w=g==='bell'?BELL:X[g]||HK.glyph(g,z<40?'solid24':'solid'),f=FOOTX[g]??FOOT[g]?.[1]??45;return`<svg x="${f1(x)}" y="${f1(y-f*z/48)}" width="${z}" height="${z}" viewBox="0 0 48 48" style="color:${v(c)}${o}">${w}</svg>`};
const hair=(y,x0=24,x1=388,c='key-line',w=1)=>`<path d="M${x0} ${y}H${x1}" stroke="${v(c)}" stroke-width="${w}"/>`;
// a switch is a line with a ring at its left end (off) or a full disc at its right end (on)
const knob=(x,y,on)=>hair(y,x,x+58,on?'bone':'bone-3',on?5:3)+(on?`<circle cx="${x+45}" cy="${y}" r="13.500" fill="${v('bone')}"/>`:`<circle cx="${x+12.5}" cy="${y}" r="11.500" fill="${v('ground')}" stroke="${v('bone-2')}" stroke-width="3"/>`);
/* a row: a sign standing on the row's line, a name, one line under it, something at the end */
const row=(y,h,{g,name,sub,end,sub2,c='bone-2',z=40,line=1})=>(g?sign(g,24,y+h-3,z,c):'')+text(name,78,y+h-33.5,19)+text(sub,78,y+h-11.5,16,{w:500,c:'bone-2'})+(end?text(end,388,y+h-33.5,16,{w:500,c:'bone-2',a:'end'}):'')+(sub2||'')+(line?hair(y+h):'');
// the light at the foot of a page: listening | off | alert (cx: where)
const foot=(state,{cx=206,k=1}={})=>state==='off'?sky(PAGE,{warm:0,cold:.9})+hair(PAGE.Y,-2,414,'bone-3',3):sky(PAGE,{warm:.8*k,cold:.42*k})+strata(PAGE,.75*k)+shine(PAGE,cx,.8)+line(PAGE,{cx});
const TABS=(live,on)=>[['live:'+live,'Drive'],['map','Map'],['logs','Logs'],['setup','Setup']].map((t,i)=>i===on?[...t,1]:t);
const page=({state='listening',live=state,on,body='',html='',say,k=1})=>`<svg class="hz" role="img" aria-label="${say}" width="412" height="915">${foot(state,{k})}${body}</svg>${keys(PAGE,TABS(live,on))}${html}`;


const HZ={PAGE,X,MARK,mark,icon512,icon,sign,hair,knob,row,foot,TABS,page,wake,road,band,source,seatW,clash,word,turn,zone,shine,tw,fit,halves,NUM,LIGHT,LIGHT3,HEAVY,NARROW,num,PLACE,curve,path,sun,hill,both,eclipse,far,torn,tiny,pane,asleep,first,sky,SKY,strata,line,speed,words,tagged,loss,keys,screen,K0,K1,G,glyph,pic,stand,text,stops,rad,linv,linh,lina,v,f1,ID,BELL,FOOT,LIT,KEY,FEET};
return HZ})();
