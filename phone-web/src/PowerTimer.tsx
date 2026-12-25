import { useEffect, useState } from 'react';
import { type PhoneClient, type Value } from './api';
import { ChoiceField, Group, Row } from './widgets';

type Props = {
  client:PhoneClient;
  busy:boolean;
  run:(domain:string,field:string,value:Value)=>Promise<boolean>;
  close:()=>void;
};
type Parts=[string,string];
type SleepAction=-1|0|1;

function clock(minutes:number) {
  return [Math.floor(minutes/60),minutes%60].map(n=>String(n).padStart(2,'0')).join(':');
}
function toParts(minutes:number):Parts {
  return clock(minutes).split(':') as Parts;
}
function minutesOf(parts:Parts) {
  return Number(parts[0])*60+Number(parts[1]);
}
function validParts(parts:Parts) {
  return parts.every(part=>/^\d{1,2}$/.test(part))&&Number(parts[0])<24&&Number(parts[1])<60;
}
function projectedTime(at:number,now:number,timeZone:string) {
  const date=new Intl.DateTimeFormat('zh-CN',{timeZone,month:'numeric',day:'numeric'});
  const time=new Intl.DateTimeFormat('zh-CN',{timeZone,hour:'2-digit',minute:'2-digit',hourCycle:'h23'}).format(at);
  return (date.format(now)!==date.format(at)?'明天 ':time>='18:00'?'今晚 ':'今天 ')+time;
}

function TimeEditor({clockMode,parts,setParts,label,disabled}:{clockMode:boolean;parts:Parts;setParts:(parts:Parts)=>void;label:string;disabled:boolean}) {
  if(clockMode)return <input aria-label={label} type="time" disabled={disabled} value={clock(minutesOf(parts))}
    onChange={e=>{if(e.target.value)setParts(e.target.value.split(':') as Parts);}}/>;
  return <>{['小时','分钟'].map((unit,i)=><label key={unit} className="timer-part">
    <input type="text" inputMode="numeric" aria-label={label+unit} disabled={disabled}
      value={parts[i]} onFocus={e=>e.currentTarget.select()} onChange={e=>{
        const value=e.target.value;
        if(/^\d{0,2}$/.test(value))setParts(i===0?[value,parts[1]]:[parts[0],value]);
      }}/>{unit}
  </label>)}</>;
}

export function PowerTimer({client,busy,run,close}:Props) {
  const power=client.frame!.domains.power;
  const once=Number(power.sleepAt),repeat=Number(power.dailySleepMinute);
  const onceWake=Number(power.onceWakeAt),dailyWake=Number(power.dailyWakeMinute);
  const savedSleepEnabled=(daily:boolean)=>daily?repeat>=0:once>0;
  const savedShutdown=(daily:boolean)=>(daily?power.dailyShutdown:power.onceShutdown)===true;
  const savedWakeEnabled=(daily:boolean)=>daily?dailyWake>=0:onceWake>0;
  const savedSleepAction=(daily:boolean):SleepAction=>savedSleepEnabled(daily)?(savedShutdown(daily)?1:0):-1;
  const visibleSleepAction=(daily:boolean):SleepAction=>savedSleepAction(daily)===1&&savedWakeEnabled(daily)?0:savedSleepAction(daily);
  const initialSleepMinutes=(daily:boolean)=>daily?(repeat<0?23*60:repeat):Number(power.sleepMinutes);
  const initialWakeMinutes=(daily:boolean)=>daily?(dailyWake<0?7*60:dailyWake):(onceWake>0?Number(power.onceWakeMinutes):8*60);
  const [daily,setDaily]=useState(repeat>=0||dailyWake>=0);
  const [sleepAction,setSleepAction]=useState<SleepAction>(()=>visibleSleepAction(daily));
  const [wakeOn,setWakeOn]=useState(()=>savedWakeEnabled(daily));
  const [sleepParts,setSleepParts]=useState<Parts>(()=>toParts(initialSleepMinutes(daily)));
  const [wakeParts,setWakeParts]=useState<Parts>(()=>toParts(initialWakeMinutes(daily)));
  const [time,setTime]=useState(Date.now);
  const now=time+Number(client.metadata?.clockOffsetMs||0);
  const sleepMinutes=minutesOf(sleepParts),wakeMinutes=minutesOf(wakeParts);
  const hasActions=sleepAction>=0||wakeOn;
  const sleepLabel=daily?(sleepAction===1?'关机时间':'待机时间'):(sleepAction===1?'关机倒计时':'待机倒计时');
  useEffect(()=>{
    const timer=window.setTimeout(()=>setTime(Date.now()),60000-now%60000);
    return ()=>window.clearTimeout(timer);
  },[now]);

  function select(repeating:boolean) {
    if(repeating===daily)return;
    setDaily(repeating);
    setSleepAction(visibleSleepAction(repeating));
    setWakeOn(savedWakeEnabled(repeating));
    setSleepParts(toParts(initialSleepMinutes(repeating)));
    setWakeParts(toParts(initialWakeMinutes(repeating)));
    setTime(Date.now());
  }
  function toggleAction(value:number) {
    if(value===0){
      setSleepAction(sleepAction===0?-1:0);
    }else if(value===1){
      if(sleepAction===1)setSleepAction(-1);
      else{
        setSleepAction(1);
        setWakeOn(false);
      }
    }else{
      const next=!wakeOn;
      setWakeOn(next);
      if(next&&sleepAction===1)setSleepAction(0);
    }
  }

  const sleepInvalid=sleepAction>=0&&(!validParts(sleepParts)?'小时可填 0 至 23，分钟可填 0 至 59':!daily&&sleepMinutes===0?'倒计时至少为 1 分钟':'');
  const wakeInvalid=wakeOn&&(!validParts(wakeParts)?'小时可填 0 至 23，分钟可填 0 至 59':!daily&&wakeMinutes===0?'倒计时至少为 1 分钟':'');
  const conflict=sleepAction===1&&wakeOn?'彻底关机后无法定时唤醒，请将到时执行改为待机'
    :sleepAction>=0&&wakeOn&&sleepMinutes===wakeMinutes?'唤醒时间不能与待机或关机时间相同':'';
  const problem=sleepInvalid||wakeInvalid||conflict||(!hasActions?'请选择到时执行的动作':'');
  const changed=sleepAction!==savedSleepAction(daily)
    ||sleepAction>=0&&sleepMinutes!==initialSleepMinutes(daily)
    ||wakeOn!==savedWakeEnabled(daily)
    ||wakeOn&&wakeMinutes!==initialWakeMinutes(daily);
  const enabled=savedSleepEnabled(daily)||savedWakeEnabled(daily);
  const done=enabled&&!changed;
  const connected=power.timerAvailable===true;
  const adb=power.adbAvailable===true;
  const supported=power.shutdownAvailable===true;
  const wakeAvailable=adb&&!power.wakeProblem;
  const requirements=(sleepAction<0||(sleepAction===1?adb&&supported:connected))&&(!wakeOn||wakeAvailable);
  const hint=wakeOn?(!wakeAvailable?String(power.wakeProblem||'待机唤醒需连接本机 ADB'):
      sleepAction===1?'彻底关机后无法定时唤醒，请改选待机':'仅可从待机唤醒。彻底关机或断电后无法自动开机。')
    :sleepAction<0?'请选择到时执行的动作'
    :!connected?String(power.standbyRequirement):!adb?'待机可用，关机需连接本机 ADB':
    power.checkingShutdown?'正在检查关机支持情况':
    !supported?'无法确认支持彻底关机，仅可设置待机':sleepAction===1?'彻底关机后，下次使用需重新开机':'按遥控器电源键可唤醒电视';

  const timeZone=client.metadata?.timeZone||'UTC';
  const sleepAt=once&&sleepMinutes===initialSleepMinutes(daily)?once:now+sleepMinutes*60000;
  const wakeAt=onceWake&&wakeMinutes===initialWakeMinutes(daily)?onceWake:now+wakeMinutes*60000;
  const preview:string[]=[];
  if(sleepAction>=0)preview.push((daily?'每天 '+clock(sleepMinutes):projectedTime(sleepAt,now,timeZone))+'  '+(sleepAction===1?'关机':'待机'));
  if(wakeOn)preview.push((daily?'每天 '+clock(wakeMinutes):projectedTime(wakeAt,now,timeZone))+'  唤醒');

  async function save(cancel=false) {
    if(!cancel&&problem)return;
    const sleep=!cancel&&sleepAction>=0;
    const plan={daily,sleep,sleepMinutes,shutdown:sleep&&sleepAction===1,wake:!cancel&&wakeOn,wakeMinutes,revision:power.timerRevision};
    if(await run('power','timerPlan',plan))close();
  }
  return <div className="power-timer">
    <div className="timer-tabs" role="group" aria-label="定时类型">
      <button type="button" aria-pressed={!daily} disabled={busy} onClick={()=>select(false)}>单次定时</button>
      <button type="button" aria-pressed={daily} disabled={busy} onClick={()=>select(true)}>每日定时</button>
      <span>{changed?'修改中':enabled?'已开启':'未开启'}</span>
    </div>
    <Group>
      {sleepAction>=0&&<Row title={sleepLabel} hint={daily?'电视当地时间':undefined}>
        <TimeEditor clockMode={daily} parts={sleepParts} setParts={setSleepParts} label={sleepLabel} disabled={busy}/>
      </Row>}
      {wakeOn&&<Row title={daily?'唤醒时间':'唤醒倒计时'}>
        <TimeEditor clockMode={daily} parts={wakeParts} setParts={setWakeParts} label={daily?'唤醒时间':'唤醒倒计时'} disabled={busy}/>
      </Row>}
      <ChoiceField title="到时执行" multiple
        options={[{value:0,title:'待机'},{value:1,title:'关机',disabled:!supported},{value:2,title:'唤醒'}]}
        value={[...(sleepAction>=0?[sleepAction]:[]),...(wakeOn?[2]:[])]}
        disabled={busy} onChange={value=>toggleAction(Number(value))} hint={hint}/>
    </Group>
    {connected&&power.exactTimer===false&&<p className="section-note">未开启精确定时，后台执行可能延迟</p>}
    {!!power.lastSleepResult&&<p className="section-note">{String(power.lastSleepResult)}</p>}
    <p className="timer-preview" aria-live="polite">{problem||<>{done?'':'预计'}{preview.join('  ')}</>}</p>
    {!done&&<button type="button" className="primary-button" disabled={busy||!!problem||!requirements}
      onClick={()=>void save()}>{!enabled?'开启定时':'保存修改'}</button>}
    {enabled&&<button type="button" className="secondary-button" disabled={busy}
      onClick={()=>void save(true)}>{daily?'关闭每日定时':'取消本次定时'}</button>}
  </div>;
}
