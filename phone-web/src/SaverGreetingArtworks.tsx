import { useState } from 'react';
import type { PhoneClient, Value } from './api';
import { ConfirmDialog, EmptyState, Group, Icon, ResourceImage, fileSize } from './widgets';

type Item = { id:string; name:string; version:number; bytes:number; ready:boolean; update:boolean };
export type GreetingLibrary = {
  items:Item[];
  busy:string;
  checking:boolean;
  percent:number;
  notice?:string;
  error?:string;
};

export function greetingArtworkLabel(library:unknown, selected:unknown){
  const id=typeof selected==='string'?selected:'';
  if(!id)return '未选择';
  const items=(library as GreetingLibrary|undefined)?.items||[];
  const item=items.find(item=>item.id===id);
  if(!item)return '未下载';
  return item.ready?item.name:`${item.name}  未下载`;
}

function summary(item:Item, library:GreetingLibrary, selected:string){
  if(library.busy===item.id)return library.percent>0?'下载中 '+library.percent+'%':'准备下载';
  if(item.id===selected&&!item.ready)return '需重新下载';
  if(item.update)return item.id===selected?'使用中  有更新':'有更新';
  if(item.ready)return item.id===selected?'使用中':'已下载';
  return `未下载  ${fileSize(item.bytes)}`;
}

export function SaverGreetingArtworks({client,disabled,run,back}:{
  client:PhoneClient;
  disabled:boolean;
  run:(field:string,value:Value)=>Promise<boolean>;
  back:()=>void;
}){
  const [removeId,setRemoveId]=useState('');
  const library=(client.values().saverGreetingLibrary||{items:[],busy:'',checking:false,percent:0}) as GreetingLibrary;
  const selected=typeof client.values().saverGreetingArtwork==='string'?String(client.values().saverGreetingArtwork):'';
  const items=Array.isArray(library.items)?library.items:[];
  const busy=!!library.busy||library.checking;
  const blocked=disabled||busy;
  const remove=items.find(item=>item.id===removeId);
  async function select(item:Item){
    if(blocked)return;
    const action=!item.ready?(item.id===selected||item.update?'retry':'download')
      :item.update?'retry':'use';
    if(await run(action,item.id)&&action==='use')back();
  }
  return <>
    <div className="media-tabs rotation-tools">
      <span className="section-note" role="status">{library.checking?'正在刷新素材库':library.busy?'正在下载  '+library.percent+'%':''}</span>
      <button type="button" className="text-action" disabled={disabled||library.checking}
        onClick={()=>void run('refresh',true)}>{library.checking?'刷新中':'刷新'}</button>
    </div>
    {!!library.busy&&<progress style={{display:'block',width:'100%',height:4}} aria-label="节日素材下载进度" max={100} value={library.percent}/>}
    {library.error?<p role="alert" className="form-error">{library.error}</p>:library.notice&&<p className="section-note" role="status">{library.notice}</p>}
    {items.length?<Group>{items.map(item=><div className="media-option" key={item.id}>
      <button type="button" className="media-choice" disabled={blocked} onClick={()=>void select(item)}>
        <ResourceImage src={client.resource(`api/resources/saver-library/${encodeURIComponent(item.id)}?v=${item.version}`)} alt=""/>
        <span><strong>{item.name}</strong><small>{summary(item,library,selected)}</small></span>
        {item.id===selected&&item.ready&&<Icon name="CheckIcon" className="blue"/>}
      </button>
      {item.ready&&<button type="button" className="icon-button danger" disabled={blocked} aria-label={`删除${item.name}`}
        onClick={()=>setRemoveId(item.id)}><Icon name="TrashIcon"/></button>}
    </div>)}</Group>:<EmptyState icon="ImageIcon" title={library.checking?'正在读取节日素材':'暂无可用的节日素材'}/>}
    {remove&&<ConfirmDialog title={`删除“${remove.name}”？`} cancelLabel="取消" confirmLabel="删除"
      busyLabel="正在删除" busy={disabled} destructive onCancel={()=>setRemoveId('')}
      onConfirm={()=>{const id=remove.id;setRemoveId('');void run('remove',id);}}>
      原始文件不受影响；如正在使用，屏保会恢复跟随桌面。
    </ConfirmDialog>}
  </>;
}
