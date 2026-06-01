import os

for root, dirs, files in os.walk(r'f:\lem helem\helmfaras\app\src\main\java'):
    for file in files:
        if file.endswith('.kt'):
            path = os.path.join(root, file)
            with open(path, 'r', encoding='utf-8') as f:
                content = f.read()
            
            if 'Locale("id", "ID")' in content:
                content = content.replace('Locale("id", "ID")', 'Locale.Builder().setLanguage("id").setRegion("ID").build()')
                with open(path, 'w', encoding='utf-8') as f:
                    f.write(content)
                print(f"Updated {file}")
