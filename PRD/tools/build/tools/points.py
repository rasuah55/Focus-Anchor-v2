"""Numbers every point under every idea of the intent document, so coverage can be checked by a script."""
import re,sys,json
src=open(sys.argv[1],encoding='utf-8').read().split('\n')
ideas={};cur=None;title={};stop=False
for i,l in enumerate(src,1):
    m=re.match(r'^### ([A-Z]\d+) · (.+)$',l)
    if m: cur=m[1];title[cur]=m[2];ideas[cur]=[];continue
    if re.match(r'^#{1,3} ',l): cur=None;continue
    if cur is None: continue
    m=re.match(r'^(\s*)- (.+)$',l)
    if m: ideas[cur].append((i,re.sub(r'\[([^\]]+)\]\([^)]+\)',r'\1',m[2])));continue
    m=re.match(r'^\d+\. (.+)$',l)
    if m: ideas[cur].append((i,m[1]));continue
    m=re.match(r'^\*\*Answered[^*]*\*\*(.+)$',l)
    if m: ideas[cur].append((i,'Answered:'+m[1]))
out=['# The points of the intent document, numbered','','Made by a script from the intent document, so every point can be ticked off. The first number is the idea; the second is the point\'s place under it. Wording is the user\'s own.','']
n=0
for k,v in ideas.items():
    out.append(f'## {k} · {title[k]}');out.append('')
    for j,(ln,t) in enumerate(v,1):
        n+=1;out.append(f'- **{k}-{j:02d}** {t}')
    out.append('')
open(sys.argv[2],'w',encoding='utf-8',newline='\n').write('\n'.join(out))
print(n,{k:len(v) for k,v in ideas.items()})
