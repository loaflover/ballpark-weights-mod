const fs=require('fs');const {Server,sleep}=require('./common.js');const [dir,java,...args]=process.argv.slice(2)
;(async()=>{const s=new Server(dir,java,args);try{await s.start(400000)
 console.log('  '+(s.log.match(/Estimated the weight.*/)||['NO ESTIMATE LINE'])[0])
 const r=await s.ask('ballpark report',/Estimated \d+ blocks:[\s\S]*?(?=\n\[)/);console.log(r&&r[0]);s.ok(!!r,'report works')
 const e=await s.ask('ballpark export',/Wrote (\d+) weights/);s.ok(!!e,'export works')
 s.say('forceload add 0 0 40 0');await sleep(1500)
 const L=fs.readFileSync(__dirname+'/bp-blocks.txt','utf8').trim().split('\n');let i=0
 for(const b of L){const x=(i%16)*2,y=100+2*Math.floor(i/16);i++;const a=await s.ask(`setblock ${x} ${y} 0 ${b}`,/Changed the block|Could not set|Unknown block|Expected/);const m=await s.ask(`ballpark inspect ${x} ${y} 0`,/\S+ weighs .*/);console.log('  '+(m?m[0]:b+' ?? '+a))}
 s.say('stop');await new Promise(r=>s.p.on('exit',r));fs.writeFileSync(dir+'/test.log',s.log)
 console.log((s.log.match(/.*ballpark.*(ERROR|Exception).*/gi)||[]).slice(0,5).join('\n'))
}catch(e){console.log('ERROR',e.message);s.fails++;try{s.p.kill('SIGKILL')}catch{}}
fs.writeFileSync(dir+'/test.log',s.log);console.log(s.fails?'FAILED':'DONE');process.exit(s.fails?1:0)})()
