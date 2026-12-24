import glob,re,html,sys
sys.stdout.reconfigure(encoding='utf-8')
for f in glob.glob('*/build/test-results/**/*.xml',recursive=True):
    s=open(f,encoding='utf-8').read()
    for m in re.finditer(r'<testcase name="([^"]+)" classname="([^"]+)"[^>]*>\s*<failure message="([^"]*)"',s): print(m[2].split('.')[-1],m[1],'->',html.unescape(m[3])[:900])
