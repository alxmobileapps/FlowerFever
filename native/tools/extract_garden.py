import re, json, base64, os, sys
src='/tmp/fbw.5g8Y/www'; out='/home/claude/flowerfever/native/app/src/main/assets'
def objs(path):
    s=open(path).read(); res={}
    for m in re.finditer(r'window\.([A-Z_]+)\s*=\s*', s):
        name=m.group(1); i=m.end()
        if s[i]=='"': v,_=json.JSONDecoder().raw_decode(s[i:])
        else: v,_=json.JSONDecoder().raw_decode(s[i:])
        res[name]=v
    return res
def dataurl(u, base):
    m=re.match(r'data:image/(\w+);base64,(.*)',u,re.S); ext={'jpeg':'jpg','svg+xml':'svg'}.get(m.group(1),m.group(1))
    p=f'{base}.{ext}'; open(os.path.join(out,p),'wb').write(base64.b64decode(m.group(2))); return p
g=objs(src+'/garden-plants.js')
os.makedirs(out+'/garden',exist_ok=True)
json.dump(g['GARDEN_PLANTS'],open(out+'/garden/plants.json','w'),separators=(',',':'))
print('plants',len(g['GARDEN_PLANTS']), 'art', len(g['GARDEN_ART']), type(g['GARDEN_OVERVIEW']))
for k,v in g['GARDEN_ART'].items(): dataurl(v,'garden/'+k)
dataurl(g['GARDEN_OVERVIEW'],'garden/overview')
b=objs(src+'/bouquets.js')
print('bouquets', type(b['BOUQUETS']), len(b['BOUQUETS']), 'albums', type(b['BOUQUET_ALBUMS']))
bq=b['BOUQUETS']; sample=bq[0] if isinstance(bq,list) else list(bq.items())[0]
print(str(sample)[:300]); print(str(b['BOUQUET_ALBUMS'])[:400])
os.makedirs(out+'/bouquets',exist_ok=True)
meta=[]
for q in bq:
    p=dataurl(q['img'],f"bouquets/b{q['no']}"); d={k:v for k,v in q.items() if k!='img'}; d['img']=p; meta.append(d)
json.dump({'bouquets':meta,'albums':b['BOUQUET_ALBUMS']},open(out+'/bouquets/bouquets.json','w'),separators=(',',':'))
print('bq done')
