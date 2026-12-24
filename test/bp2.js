const fs=require('fs');const {Server}=require('./common.js');const [dir,java,...args]=process.argv.slice(2)
;(async()=>{const s=new Server(dir,java,args);try{
 await s.start();s.say('forceload add 0 0');await s.ask('ballpark export',/Wrote (\d+)/);const look=async()=>{await s.ask('setblock 2 100 2 handcrafted:oak_table',/Changed|Could not/);return (await s.ask('ballpark inspect 2 100 2',/weighs .*/)||[])[0]}
 let a=await look();s.ok(/estimated: wood/.test(a),'before: '+a);const rep=await s.ask('ballpark report',/handcrafted: .*/);console.log('  '+rep);await s.stop()
 fs.cpSync(dir+'/ballpark-export',dir+'/world/datapacks/fixed',{recursive:true});const f=dir+'/world/datapacks/fixed/data/ballpark_weights/physics_block_properties/handcrafted/oak_table.json';fs.writeFileSync(f,fs.readFileSync(f,'utf8').replace(/"sable:mass": [\d.]+/,'"sable:mass": 3.5'))
 await s.start();a=await look();s.ok(/weighs 3.5 \(chosen/.test(a),'hand-corrected data pack wins: '+a);const e=await s.ask('ballpark report',/Estimated (\d+) blocks/);s.ok(e&&e[1]=='0','nothing left to estimate: '+(e&&e[0]));s.ok(!/Error while loading physics/.test(s.log),'export loads without errors');await s.stop()
}catch(e){console.log('ERROR',e.message);s.fails++;try{s.p.kill('SIGKILL')}catch{}}console.log(s.fails?'FAILED':'ALL PASSED');process.exit(s.fails?1:0)})()
