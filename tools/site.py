"""Makes the two web pages that Google Play asks for: the privacy policy and the account deletion page.
Fill in fitx.contactName and fitx.contactEmail in gradle.properties first, then run: python3 tools/site.py"""
import html, os, re
root = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); props = dict(l.strip().split('=', 1) for l in open(f'{root}/gradle.properties', encoding='utf8') if '=' in l and not l.startswith('#'))
name, email = props.get('fitx.contactName', '').strip(), props.get('fitx.contactEmail', '').strip()
who = html.escape(name) if name else '<mark>YOUR NAME</mark>'; mail = f'<a href="mailto:{html.escape(email)}">{html.escape(email)}</a>' if email else '<mark>YOUR EMAIL</mark>'
CSS = "body{margin:0;background:#f7f9fc;color:#131a2a;font:17px/1.6 system-ui,sans-serif}main{max-width:42rem;margin:0 auto;padding:2.5rem 1.25rem 4rem}h1{font-size:2rem;line-height:1.2}h2{font-size:1.25rem;margin-top:2rem}a{color:#0b57d0}mark{background:#ffd54a}@media(prefers-color-scheme:dark){body{background:#0a1020;color:#e9eefb}a{color:#9ec5ff}mark{color:#111}}"
page = lambda title, body: f'<!doctype html>\n<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>{title}</title><style>{CSS}</style></head><body><main><h1>{title}</h1>\n{body}\n</main></body></html>\n'
fill = lambda t: html.escape(t).replace('{name}', who).replace('{email}', mail)
parts = [p.strip() for p in open(f'{root}/app/src/main/assets/privacy_policy.md', encoding='utf8').read().split('\n\n') if p.strip()]; body = []
for p in parts:
    lines = p.split('\n')
    if lines[0].startswith('# '): body.append(f'<h2>{fill(lines[0][2:])}</h2>'); lines = lines[1:]
    if lines: body.append(f'<p>{fill(" ".join(lines))}</p>')
delete = f"""<p>You can delete your FitX account and everything saved with it at any time.</p>
<h2>In the app</h2><p>Open FitX, go to Profile, then Privacy and data, and choose Delete my account and data. Enter your password to confirm. Your account, plan, workouts, measurements and character are removed at once, on your phone and in the cloud.</p>
<h2>Without the app</h2><p>Write to {mail} from the email address of your account, with the subject "Delete my FitX account". Your account and all data saved with it are deleted within 30 days, and you get an answer when it is done.</p>
<h2>What is deleted</h2><p>Your email address and user number, name, age, height, weight, goals, limits, workouts, streak, character and settings. Nothing is kept.</p><p><a href="privacy.html">Privacy policy</a></p>"""
os.makedirs(f'{root}/docs/site', exist_ok=True)
for f, t, b in [('privacy.html', 'Privacy policy for FitX', '\n'.join(body)), ('delete-account.html', 'Delete your FitX account', delete), ('index.html', 'FitX', '<p><a href="privacy.html">Privacy policy</a></p><p><a href="delete-account.html">Delete your account</a></p>')]: open(f'{root}/docs/site/{f}', 'w', encoding='utf8').write(page(t, b))
print('docs/site is ready' + ('' if name and email else ', but your name and email are still missing in gradle.properties'))
