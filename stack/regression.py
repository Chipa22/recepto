import threading,socketserver,re
codes=[]
class Mail(socketserver.StreamRequestHandler):
 def handle(self):
  def send(msg):self.wfile.write(msg+b'\r\n')
  send(b'220 localhost')
  for l in self.rfile:
   if l.startswith(b'EHLO'):send(b'250-localhost\r\n250 AUTH PLAIN')
   elif l.startswith(b'AUTH'):send(b'235 OK')
   elif l.startswith(b'DATA'):
    send(b'354 ready')
    msg=b''.join(iter(self.rfile.readline,b'.\r\n'))
    codes.extend(re.findall(rb'code is: (\d+)',msg))
    send(b'250 OK')
   elif l.startswith(b'QUIT'):send(b'221 bye');return
   else:send(b'250 OK')

import json, os, uuid, urllib.request, urllib.error
from concurrent.futures import ThreadPoolExecutor
local = 'QA_JAVA' in os.environ
hosts = ['127.0.0.1:18410','127.0.0.1:18411','127.0.0.1:18412'] if local else ['autentigo:8080','rajtigo:8081','recepto:8082']
client = urllib.request.build_opener(urllib.request.ProxyHandler({}))

def request(path, data=None, token='', status=200, method=None, service=0):
    req = urllib.request.Request('http://'+hosts[service]+'/v1/'+path,
        json.dumps(data).encode() if data is not None else None,
        {'Content-Type':'application/json'}, method=method)
    if token:
        req.add_header('Authorization','Bearer '+token)
    try:
        response = client.open(req,timeout=20)
    except urllib.error.HTTPError as ex:
        response = ex
    print(req.get_method(),path,response.code,flush=True)
    if status and response.code != status:
        raise AssertionError((path, response.code, status))
    if not status:
        return response.code
    return json.loads(response.read() or b'{}') if response.code==200 else {}

def signup():
    email = dict(email=uuid.uuid4().hex+'@example.com')
    account = dict(email,password='Testcase42!')
    request('users', account, status=400)
    request('users:requestRegistrationCode', email)
    code = codes.pop().decode()
    request('users:requestRegistrationCode', email)
    assert not codes
    for bad in ['', ' '*10,'short','x'*129]:
        request('users', dict(account,password=bad,code=code),status=400)
    request('users',dict(account,code=code))
    request('users',dict(account,code=code),status=400)
    return account,request('sessions',dict(basic=account))

def test():
    a, first = signup()
    b, second = signup()
    request('users:requestPasswordReset',dict(email=a['email']))
    reset = dict(email=a['email'],code=codes.pop().decode(),new_password='Changed42!')
    request('users:confirmPasswordReset',dict(reset,new_password=''),status=400)
    with ThreadPoolExecutor(2) as pool:
        results = list(pool.map(lambda _:request('users:confirmPasswordReset',reset,status=None),range(2)))
        assert sorted(results)==[200,400]
    request('users:confirmPasswordReset',reset,status=400)
    request('sessions',dict(basic=a),status=401)
    new = request('sessions',dict(basic=dict(a,password=reset['new_password'])))
    for session,expected in [(first,401),(new,200),(second,200)]:
        request('sessions:refresh',token=session['refresh_token'],method='POST',status=expected)
    request('users:requestPasswordReset',dict(email=b['email']))
    code=codes.pop().decode()
    wrong='000000' if code!='000000' else '111111'
    for value in [wrong]*5+[code]:
        request('users:confirmPasswordReset',dict(reset,email=b['email'],code=value),status=400)
    token=new['access_token']
    request('resourceTypes',dict(namespace='test',name='recipe',description='Test'),token,403,service=1)
    body=dict(title='😀'*150,ingredients=['Salt'],steps=['Mix'],cooking_minutes=10,
              image_url='HTTPS://example.org:65535/a',allergens=['milk']*32)
    rid=request('recipes',body,token,service=2)['id']
    path='recipes/'+rid
    for change in [dict(title='😀'*151),dict(allergens=['milk']*33)]+[
            dict(image_url='https://example.org:'+x+'/a') for x in ('0','65536','99999','')]:
        request('recipes',dict(body,**change),token,400,service=2)
        request(path,dict(body,**change),token,400,'PUT',2)
    request(path,body,second['access_token'],404,'PUT',2)
    request(path,None,token,204,'DELETE',2)
    print('PASS')

if __name__ == '__main__':
    socketserver.TCPServer.allow_reuse_address=True
    with socketserver.TCPServer(('127.0.0.1' if local else '0.0.0.0',18525),Mail) as mail:
        threading.Thread(target=mail.serve_forever,daemon=True).start()
        try:
            test()
        finally:
            mail.shutdown()
