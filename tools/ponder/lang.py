"""
Writes the Ponder text keys into the lang files.

    python tools/ponder/lang.py

English comes straight from the scenes' source: each scene's title and its texts in the order they are shown, which
is how Ponder numbers them. Portuguese is kept here, keyed the same way; a scene whose English count changed without
an updated translation fails loudly instead of shipping mismatched lines.
"""
import json
import os
import re

ROOT = os.path.join(os.path.dirname(__file__), '..', '..')
SCENES = os.path.join(ROOT, 'src', 'main', 'java', 'dev', 'timebreaker', 'ponder')
LANG = os.path.join(ROOT, 'src', 'main', 'resources', 'assets', 'timebreaker', 'lang')

STRING = r'"((?:[^"\\]|\\.)*)"'

PT_BR = {
    'ring_assembly': ['Montando um Anel Acelerador', [
        'Os Tubos de Feixe se conectam como os canos de fluido, virando as curvas sozinhos',
        'Feche o laço num só nível. Um anel precisa de pelo menos 12 peças, e pode ser tão redondo quanto você quiser',
        'Toda curva precisa de um Dipolo a no máximo duas peças. Encapsule um tubo com ele para curvar o feixe',
        'Encapsule tubos com Quadrupolos para focar o feixe. Sem um pelo menos a cada 12 peças, ele se espalha nas paredes',
        'Cavidades de RF aceleram o feixe com força rotacional. De pé recebem um eixo por cima ou por baixo; deitadas, pelo lado',
        'Todas as cavidades de um anel precisam girar na mesma velocidade e no mesmo sentido, ou o feixe sai de fase',
        'Um Injetor de Partículas virado para o anel o controla. Olhe para ele com os Óculos para conferir o anel',
        'Um sinal de redstone no injetor liga o feixe',
        'Um anel tão pequeno não guarda energia suficiente para o nível 1. Anéis mais largos e com mais cavidades guardam',
    ]],
    'ring_level_one': ['Nível 1: Rebobinando a Área', [
        'O feixe se estabiliza onde o empurrão das cavidades iguala o que ele irradia. Anéis mais largos irradiam menos, então guardam mais energia',
        'Este anel tem 17 blocos de diâmetro e três cavidades a 256 RPM. O feixe dele se estabiliza perto de 1860 de energia: nível 1',
        'Ligue o injetor. Um feixe verde significa nível 1',
        'No nível 1, o anel grava a área dentro dele sem parar: 30 segundos para trás no começo do nível 1, até 5 minutos perto da zona instável',
        'Um pulso de redstone num Descarregador Temporal ao lado do injetor gasta o feixe para rebobinar tudo lá dentro',
        'As máquinas e o próprio anel ficam como estão. Depois, o feixe precisa se acumular de novo antes do próximo rebobinar',
        'Os Óculos no injetor mostram o anel, o feixe e o que falta para o próximo nível',
    ]],
    'ring_day_zero': ['Nível 2: Chegando ao Dia Zero', [
        'O Dia Zero pede muito mais energia. No caminho, o feixe atravessa a zona instável, de 4500 a 7000, onde irradia quase tão rápido quanto ganha',
        'Então construa largo e redondo. Este anel tem 56 blocos de diâmetro, montado em degraus de três, para cada degrau ter um tubo reto no meio',
        'Um Dipolo vai em cada curva. Um Quadrupolo fica num tubo reto a cada 6 a 8 peças, bem dentro das 12 que o feixe aceita',
        'Dezesseis cavidades a 256 RPM, quatro de cada lado, dão o campo para atravessar. O feixe se estabiliza perto de 7800',
        'Um feixe roxo significa Dia Zero: um Núcleo Temporal dentro do anel já consegue chegar ao passado',
        'Um anel que não consegue atravessar empaca na zona instável, solta faíscas e sofre um quench. Os Óculos no injetor dizem quanto campo falta',
    ]],
    'core_containment': ['Segurando um Buraco Negro', [
        'Um Núcleo Temporal fica dentro de um anel acelerador. Quando o feixe chega ao nível 1, as colisões nele acendem um micro buraco negro',
        'Emissores de Contenção disparam um feixe de carga no buraco, movidos pelo eixo atrás deles',
        'Só um buraco negro carregado pode ser empurrado por um campo, e só onde as forças se equilibram, então os emissores trabalham em pares opostos virados para o núcleo',
        'Cada par segura o que o emissor mais lento aguenta: 1 de massa a 128 RPM, 2 a 256',
        'No ar livre, um buraco acima de 0,5 de massa engole o ar e cresce sozinho. Feche um vaso de Vidro de Contenção em volta dele, com os emissores, para mantê-lo no vácuo',
        'Ele pode crescer até a última órbita estável, a 3 raios de Schwarzschild, alcançar o emissor ou o vidro mais próximo. Este vaso comporta cerca de 1,7 de massa',
        'Os três aros marcam o campo temporal, onde os relógios andam 5% mais devagar. Essa esfera é o que uma viagem vai levar junto',
        'Agora o núcleo está fora de alcance. Use qualquer vidro com a mão vazia: com um buraco estelar, 1 de massa ou mais, e o feixe no Dia Zero, ele leva você ao passado',
        'Nada do lado de fora do vidro é puxado. Sem um vaso, o que chegar a menos de dois raios de Schwarzschild cai de vez',
    ]],
    'core_tiers': ['Tiers de Buraco Negro', [
        'Tier I, micro: abaixo de 0,25 de massa. Buracos pequenos têm os discos mais quentes, então ele queima branco-azulado',
        'Tier II, primordial: até 1 de massa. Acima de 0,5 ele precisa estar no vácuo, senão se alimenta do ar',
        'Tier III, estelar: a partir de 1 de massa. Grande o bastante para mandar um viajante ao Dia Zero',
        'Tier IV, intermediário: a partir de 2,5 de massa. O disco é mais frio e laranja. Este vaso, de 11 blocos, comporta até 3',
        'Tier V, supermassivo: de 4,5 até 6, o máximo que três pares a 256 RPM seguram. Isso pede um vaso de 17 a 21 blocos',
        'Os Óculos no núcleo mostram o tier, o tamanho do buraco e até onde vai o campo temporal',
    ]],
    'core_breach': ['Quando a Contenção Falha', [
        'Um buraco alimentado até a capacidade fica bem no limite da contenção',
        'Se o vaso vazar, o ar que entra alimenta o buraco além do que os emissores aguentam',
        'Os feixes ainda o seguram até 110% da capacidade. Isso dá cerca de meio minuto para tapar o vazamento',
        'Passou disso, ele se solta. Como é carregado, continua preso no campo do anel, mas nada mais o alimenta nem o controla',
        'Ele engole tudo ao alcance, alguns blocos por vez, e continua crescendo: cerca de 2,7 vezes a cada 5 minutos',
        'Recapture com uma contenção que volte a segurar a massa dele, ou pare o feixe do anel para derrubá-lo. Aí ele cai, abrindo um poço até a rocha-mãe',
    ]],
}


def scenes():
    """(id, title, [texts]) for every scene, in source order."""
    found = []
    for name in sorted(os.listdir(SCENES)):
        if not name.endswith('Scenes.java'):
            continue
        source = open(os.path.join(SCENES, name), encoding='utf-8').read()
        titles = list(re.finditer(r'scene\.title\(' + STRING + r',\s*' + STRING + r'\)', source))
        for i, title in enumerate(titles):
            end = titles[i + 1].start() if i + 1 < len(titles) else len(source)
            body = source[title.end():end]
            texts = []
            # Literal .text("...") calls, and the strings of a String[] texts = {...} that a loop shows one by one.
            pattern = r'\.text\(' + STRING + r'\)|String\[\] texts = \{(.*?)\};'
            for match in re.finditer(pattern, body, re.S):
                if match.group(1) is not None:
                    texts.append(match.group(1))
                else:
                    texts.extend(re.findall(STRING, match.group(2)))
            found.append((title.group(1), title.group(2), texts))
    return found


def update(lang, entries):
    path = os.path.join(LANG, lang + '.json')
    data = json.load(open(path, encoding='utf-8'))
    data = {k: v for k, v in data.items() if not k.startswith('timebreaker.ponder.')}
    data.update(entries)
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        f.write(json.dumps(data, indent=2, ensure_ascii=False) + '\n')


def main():
    en, pt = {}, {}
    for scene_id, title, texts in scenes():
        prefix = f'timebreaker.ponder.{scene_id}.'
        en[prefix + 'header'] = title
        for n, text in enumerate(texts, 1):
            en[prefix + f'text_{n}'] = text.replace('\\"', '"')
        pt_title, pt_texts = PT_BR[scene_id]
        assert len(pt_texts) == len(texts), f'{scene_id}: {len(texts)} English lines, {len(pt_texts)} Portuguese'
        pt[prefix + 'header'] = pt_title
        for n, text in enumerate(pt_texts, 1):
            pt[prefix + f'text_{n}'] = text
        print(f'{scene_id}: {len(texts)} lines')
    update('en_us', en)
    update('pt_br', pt)


if __name__ == '__main__':
    main()
