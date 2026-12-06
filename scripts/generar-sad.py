#!/usr/bin/env python3
"""Genera el SAD (DOCX y PDF) a partir de los fuentes versionados en docs/.

Entradas:
  docs/sad/SAD.md              cuerpo del documento, con marcadores <!-- ... -->
  docs/sad/anexo-historias.md  Anexo D
  docs/adr/README.md           tabla de ADR (se inserta en la sección 8)
  docs/escenarios-de-calidad.md  escenarios (se insertan en la sección 2.2)
  docs/diagramas/*.png         figuras (se generan con PlantUML, ver docs/diagramas/README.md)

Salida: entregables/sprint-3/SAD_Banco_Preguntas_Iteracion3.{docx,pdf}

Requiere: pandoc, LibreOffice (soffice) y pdftotext (poppler-utils).

Por qué la tabla de contenido se calcula en dos pasadas: el DOCX que genera pandoc
no sabe en qué página cae cada título (eso lo decide el motor de maquetación al
convertir a PDF). Se genera una primera versión con números de página provisionales,
se convierte a PDF, se lee en qué página quedó cada título y se vuelve a generar con
los números reales. La tabla ocupa el mismo espacio en ambas pasadas, así que las
páginas no se mueven; el script lo comprueba y repite si hiciera falta.

Uso: python3 scripts/generar-sad.py [--solo-markdown]
"""
from __future__ import annotations

import argparse
import re
import shutil
import struct
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
SAD_MD = RAIZ / "docs" / "sad" / "SAD.md"
ANEXO_MD = RAIZ / "docs" / "sad" / "anexo-historias.md"
ADR_README = RAIZ / "docs" / "adr" / "README.md"
ESCENARIOS_MD = RAIZ / "docs" / "escenarios-de-calidad.md"
DIAGRAMAS = RAIZ / "docs" / "diagramas"
SALIDA = RAIZ / "entregables" / "sprint-3"
NOMBRE = "SAD_Banco_Preguntas_Iteracion3"

# Página A4 en twips (1 cm = 567 twips) con márgenes de 2 cm.
PAGINA_ANCHO, PAGINA_ALTO, MARGEN = 11906, 16838, 1134
ANCHO_UTIL_CM = 17.0   # 21 cm - 2 * 2 cm
ALTO_MAX_FIGURA_CM = 20.0
# Figuras muy anchas: se ponen en una página horizontal (29,7 x 21 cm, márgenes de 2 cm).
# Criterio de legibilidad: los PNG se generan a 150 dpi (ver docs/diagramas/README.md), así que la fuente
# de 14 px de PlantUML mide ≈ 22 px. En 17 cm (6,7 in) de ancho, una figura de 3000 px deja esa fuente en
# ≈ 3,5 pt; por encima de ese ancho la figura se pone en una página horizontal para ganar un 50 % de tamaño.
APAISADA_DESDE_PX = 3000
ANCHO_UTIL_APAISADA_CM = 25.7
ALTO_MAX_APAISADA_CM = 13.5    # deja espacio para el título de la sección y el pie de figura


# --------------------------------------------------------------------------- ensamblado

def leer(ruta: Path) -> str:
    return ruta.read_text(encoding="utf-8")


def tabla_de_adr() -> str:
    """Filas de la tabla de docs/adr/README.md, con los enlaces convertidos en texto."""
    lineas = leer(ADR_README).splitlines()
    inicio = next(i for i, l in enumerate(lineas) if l.startswith("| ADR |"))
    filas = []
    for linea in lineas[inicio:]:
        if not linea.startswith("|"):
            break
        filas.append(re.sub(r"\[(ADR-\d+)\]\([^)]*\)", r"\1", linea))
    return "\n".join(filas)


def escenarios() -> str:
    """Los escenarios, desde la primera sección hasta el final, con los títulos un nivel más abajo."""
    texto = leer(ESCENARIOS_MD)
    texto = texto[texto.index("## Seguridad"):]
    return re.sub(r"^## ", "### ", texto, flags=re.M).strip()


def ensamblar() -> str:
    md = leer(SAD_MD)
    reemplazos = {
        "<!-- ESCENARIOS -->": escenarios(),
        "<!-- ADR-TABLA -->": tabla_de_adr(),
        "<!-- ANEXO-HISTORIAS -->": leer(ANEXO_MD).strip(),
    }
    for marcador, contenido in reemplazos.items():
        if md.count(marcador) != 1:
            sys.exit(f"El marcador {marcador} debe aparecer exactamente una vez en {SAD_MD}")
        md = md.replace(marcador, contenido)
    if "<!-- TOC -->" not in md:
        sys.exit("Falta el marcador <!-- TOC --> en SAD.md")
    # En el Markdown las figuras usan la ruta relativa real (así se ven también en GitHub); aquí se
    # reducen al nombre del archivo, que pandoc busca en docs/diagramas con --resource-path.
    return md.replace("](../diagramas/", "](")


# --------------------------------------------------------------------------- tablas e imágenes

def _dividir_fila(linea: str) -> list[str]:
    """Separa una fila de tabla en celdas, sin partir las barras que van dentro de `código` o escapadas."""
    protegida = re.sub(r"`[^`]*`", lambda m: m.group(0).replace("|", "\x00"), linea.strip())
    protegida = protegida.replace("\\|", "\x01")
    celdas = protegida.strip("|").split("|")
    return [c.replace("\x00", "|").replace("\x01", "\\|").strip() for c in celdas]


def _repartir(pesos: list[float], pisos: list[float]) -> list[float]:
    """Fracciones del ancho (suman 1) proporcionales a los pesos, pero nunca por debajo de cada piso.

    Las columnas que quedarían bajo su piso se fijan en él y el resto se reparte entre las demás
    en proporción a sus pesos; se repite hasta que ninguna columna quede bajo su piso.
    """
    fijas: dict[int, float] = {}
    while True:
        libre = 1.0 - sum(fijas.values())
        suma = sum(p for i, p in enumerate(pesos) if i not in fijas)
        fracc = [fijas.get(i, libre * p / suma) for i, p in enumerate(pesos)]
        bajo = [i for i, f in enumerate(fracc) if i not in fijas and f < pisos[i]]
        if not bajo:
            return fracc
        for i in bajo:
            fijas[i] = pisos[i]


def ponderar_tablas(md: str) -> str:
    """Reescribe la fila separadora de cada tabla con guiones proporcionales al contenido.

    Pandoc reparte el ancho de las columnas según la cantidad de guiones del separador. Con
    `|---|---|` todas las columnas quedan iguales y una columna de ID queda tan ancha como una
    de texto largo. Aquí se estima el ancho de cada columna a partir de su contenido.
    """
    salida: list[str] = []
    lineas = md.split("\n")
    i = 0
    while i < len(lineas):
        if (lineas[i].startswith("|") and i + 1 < len(lineas)
                and re.fullmatch(r"\|(\s*:?-+:?\s*\|)+", lineas[i + 1].strip())):
            j = i + 2
            while j < len(lineas) and lineas[j].startswith("|"):
                j += 1
            bloque = lineas[i:j]
            filas = [_dividir_fila(l) for k, l in enumerate(bloque) if k != 1]
            n = len(filas[0])
            if all(len(f) == n for f in filas):
                pesos: list[float] = []
                pisos: list[float] = []
                for c in range(n):
                    largos = [len(re.sub(r"[`*]", "", f[c])) for f in filas]
                    medio = sum(largos) / len(largos)
                    pesos.append(max(6.0, 0.5 * medio + 0.5 * min(max(largos), 70)))
                    # Piso: que la palabra más larga de la columna quepa sin partirse. ≈ 0,19 cm por
                    # carácter a 8,5 pt más el relleno de la celda, como fracción de los 17 cm útiles. Las
                    # palabras larguísimas (rutas) no mandan: se parten donde haga falta.
                    palabra = min(14, max((len(w) for f in filas
                                           for w in re.sub(r"[`*]", "", f[c]).split()), default=1))
                    pisos.append((0.19 * palabra + 0.5) / ANCHO_UTIL_CM)
                partes = _repartir(pesos, pisos)
                guiones = [max(3, round(100 * x)) for x in partes]
                bloque[1] = "|" + "|".join("-" * g for g in guiones) + "|"
            salida.extend(bloque)
            i = j
        else:
            salida.append(lineas[i])
            i += 1
    return "\n".join(salida)


def tamano_png(ruta: Path) -> tuple[int, int]:
    with ruta.open("rb") as f:
        cabecera = f.read(24)
    if cabecera[:8] != b"\x89PNG\r\n\x1a\n":
        sys.exit(f"{ruta} no es un PNG")
    return struct.unpack(">II", cabecera[16:24])


def _seccion(ancho: int, alto: int, apaisada: bool) -> str:
    orientacion = ' w:orient="landscape"' if apaisada else ""
    return ('<w:sectPr><w:footerReference w:type="default" r:id="rIdPie1"/>'
            f'<w:pgSz w:w="{ancho}" w:h="{alto}"{orientacion}/>'
            f'<w:pgMar w:top="{MARGEN}" w:right="{MARGEN}" w:bottom="{MARGEN}" w:left="{MARGEN}" '
            'w:header="567" w:footer="567" w:gutter="0"/></w:sectPr>')


def _fin_de_seccion(apaisada: bool) -> str:
    """Párrafo que cierra la sección actual. En OOXML un <w:sectPr> dentro de un párrafo describe
    la sección que *termina* en él: el primero cierra la sección vertical y el segundo la horizontal."""
    ancho, alto = (PAGINA_ALTO, PAGINA_ANCHO) if apaisada else (PAGINA_ANCHO, PAGINA_ALTO)
    return ('```{=openxml}\n<w:p><w:pPr>' + _seccion(ancho, alto, apaisada) + '</w:pPr></w:p>\n```')


def dimensionar_figuras(md: str) -> str:
    """Da un ancho a cada figura para que quepa en la página; las muy anchas van en página horizontal.

    Si una figura horizontal viene justo después de un título y de su frase introductoria, el
    título pasa a la misma página horizontal: de lo contrario quedaría solo en una página vertical.
    """
    patron = re.compile(r"^!\[([^\]]*)\]\(([^)]+\.png)\)$")
    lineas = md.split("\n")
    salida: list[str] = []
    for linea in lineas:
        m = patron.match(linea)
        if not m:
            salida.append(linea)
            continue
        ruta = DIAGRAMAS / m.group(2)
        if not ruta.exists():
            sys.exit(f"Falta la figura {ruta}")
        ancho, alto = tamano_png(ruta)
        if ancho <= APAISADA_DESDE_PX:
            cm = min(ANCHO_UTIL_CM, ALTO_MAX_FIGURA_CM * ancho / alto)
            salida.append(f"![{m.group(1)}]({m.group(2)}){{width={cm:.1f}cm}}")
            continue
        cm = min(ANCHO_UTIL_APAISADA_CM, ALTO_MAX_APAISADA_CM * ancho / alto)
        # Punto donde se cierra la sección vertical: antes del título si lo que hay entre él y la
        # figura es solo texto corto; si no, justo antes de la figura.
        corte = len(salida)
        k = len(salida) - 1
        while k >= 0 and not salida[k].startswith("#") and len(salida) - k <= 8 \
                and not salida[k].startswith(("|", "!", "-", "```", ":::", "<")):
            k -= 1
        if k >= 0 and salida[k].startswith("#") and len(salida) - k <= 8:
            corte = k
        salida.insert(corte, _fin_de_seccion(False) + "\n")
        salida.append(f"![{m.group(1)}]({m.group(2)}){{width={cm:.1f}cm}}")
        salida.append("")
        salida.append(_fin_de_seccion(True))
    resultado = "\n".join(salida)
    # Dos figuras horizontales seguidas: se cierra la sección horizontal y se abre una vertical vacía
    # entre ambas, lo que produciría una página en blanco. Se quitan los dos cierres y se sigue en horizontal.
    return re.sub(re.escape(_fin_de_seccion(True)) + r"\s*" + re.escape(_fin_de_seccion(False)) + r"\s*",
                  "\n\n", resultado)


# --------------------------------------------------------------------------- tabla de contenido

def limpiar(titulo: str) -> str:
    return re.sub(r"[`*]", "", titulo).strip()


def encabezados(md: str) -> list[tuple[int, str]]:
    """Títulos de nivel 1 y 2 para la tabla de contenido (sin los HU del Anexo D)."""
    resultado: list[tuple[int, str]] = []
    en_codigo = False
    en_anexo_d = False
    for linea in md.split("\n"):
        if linea.startswith("```"):
            en_codigo = not en_codigo
        if en_codigo:
            continue
        m = re.match(r"(#{1,2}) (.+)", linea)
        if not m:
            continue
        nivel, texto = len(m.group(1)), limpiar(m.group(2))
        if nivel == 1:
            en_anexo_d = texto.startswith("Anexo D")
        if nivel == 2 and en_anexo_d:
            continue
        resultado.append((nivel, texto))
    return resultado


def bloque_toc(titulos: list[tuple[int, str]], paginas: dict[str, int] | None) -> str:
    filas = ["| Sección | Pág. |", "|" + "-" * 90 + "|" + "-" * 10 + "|"]
    for nivel, texto in titulos:
        pagina = str(paginas[texto]) if paginas else "00"
        sangria = " " * (nivel - 1)   # espacio em
        filas.append(f"| {sangria}{texto} | {pagina} |")
    salto = '```{=openxml}\n<w:p><w:r><w:br w:type="page"/></w:r></w:p>\n```'
    return (salto + '\n\n' + f'::: {{custom-style="TOCTitulo"}}\nTabla de contenido\n:::\n\n'
            + "\n".join(filas) + "\n\n" + salto)


# --------------------------------------------------------------------------- reference.docx

def _normalizar(s: str) -> str:
    return re.sub(r"\s+", " ", s).strip()


def crear_reference_docx(destino: Path, tmp: Path) -> None:
    """Parte del reference.docx de pandoc y le fija A4, tipografía, bordes de tabla y pie de página."""
    base = tmp / "base.docx"
    subprocess.run(["pandoc", "-o", str(base), "--print-default-data-file", "reference.docx"], check=True)
    entrada = zipfile.ZipFile(base)
    archivos = {n: entrada.read(n) for n in entrada.namelist()}

    estilos = archivos["word/styles.xml"].decode("utf-8")

    def cambiar(texto: str, viejo: str, nuevo_: str, regex: bool = False, veces: int = 0) -> str:
        """Reemplazo que falla si el texto de pandoc cambió y ya no hay nada que reemplazar."""
        if regex:
            resultado, n = re.subn(viejo, nuevo_, texto, count=veces, flags=re.S)
        else:
            n = texto.count(viejo)
            resultado = texto.replace(viejo, nuevo_, veces or -1)
        if n == 0:
            sys.exit(f"reference.docx de pandoc cambió: no encontré {viejo[:60]!r}")
        return resultado

    estilos = cambiar(estilos, r'<w:sz w:val="24" />\s*<w:szCs w:val="24" />',
                      '<w:sz w:val="21" /><w:szCs w:val="21" />', regex=True, veces=1)
    estilos = cambiar(estilos, 'w:lang w:val="en-US"', 'w:lang w:val="es-CO"')
    estilos = cambiar(estilos, 'w:asciiTheme="minorHAnsi" w:eastAsiaTheme="minorHAnsi" w:hAnsiTheme="minorHAnsi"',
                      'w:ascii="Calibri" w:hAnsi="Calibri" w:eastAsiaTheme="minorHAnsi"', veces=1)
    estilos = cambiar(estilos, 'w:asciiTheme="majorHAnsi" w:eastAsiaTheme="majorEastAsia" w:hAnsiTheme="majorHAnsi"',
                      'w:ascii="Calibri" w:hAnsi="Calibri" w:eastAsiaTheme="majorEastAsia"')
    estilos = cambiar(estilos, '<w:color w:val="4F81BD" w:themeColor="accent1" />', '<w:color w:val="1F3864" />')
    estilos = cambiar(estilos, '<w:color w:val="345A8A" w:themeColor="accent1" w:themeShade="B5" />',
                      '<w:color w:val="1F3864" />')
    estilos = cambiar(estilos, '<w:spacing w:before="180" w:after="180" />', '<w:spacing w:before="80" w:after="120" />')
    # Compact (párrafos dentro de tablas): letra de 8,5 pt. El rPr va después del pPr, como exige el esquema.
    estilos = cambiar(estilos, r'(w:styleId="Compact".*?</w:pPr>)(\s*</w:style>)',
                      r'\1<w:rPr><w:sz w:val="17" /><w:szCs w:val="17" /></w:rPr>\2', regex=True, veces=1)
    estilos = cambiar(estilos, '<w:spacing w:before="480" w:after="0" />', '<w:spacing w:before="360" w:after="100" />',
                      veces=1)
    estilos = cambiar(estilos, '<w:spacing w:before="200" w:after="0" />', '<w:spacing w:before="240" w:after="80" />',
                      veces=1)
    # Bordes en las tablas y encabezado sombreado.
    bordes = ('<w:tblBorders>'
              + "".join(f'<w:{l} w:val="single" w:sz="4" w:space="0" w:color="A6A6A6" />'
                        for l in ("top", "left", "bottom", "right", "insideH", "insideV"))
              + '</w:tblBorders>')
    estilos = cambiar(estilos, r'(w:styleId="Table".*?<w:tblInd w:w="0" w:type="dxa" />)',
                      r'\1' + bordes, regex=True, veces=1)
    estilos = cambiar(estilos, r'(<w:tblStylePr w:type="firstRow">.*?<w:tcPr>)',
                      r'\1<w:shd w:val="clear" w:color="auto" w:fill="D9E2F3" />', regex=True, veces=1)
    # Estilo del título de la tabla de contenido.
    titulo_toc = ('<w:style w:type="paragraph" w:customStyle="1" w:styleId="TOCTitulo">'
                  '<w:name w:val="TOCTitulo" /><w:basedOn w:val="Normal" /><w:next w:val="BodyText" /><w:qFormat />'
                  '<w:pPr><w:spacing w:before="240" w:after="200" /></w:pPr>'
                  '<w:rPr><w:b /><w:color w:val="1F3864" /><w:sz w:val="32" /><w:szCs w:val="32" /></w:rPr></w:style>')
    estilos = cambiar(estilos, "</w:styles>", titulo_toc + "</w:styles>")
    # Código en línea: mismo cuerpo que el texto de las tablas (8,5 pt), si no se ve desproporcionado.
    estilos = cambiar(estilos, r'(w:styleId="VerbatimChar".*?<w:rPr>)',
                      r'\1<w:sz w:val="17" /><w:szCs w:val="17" />', regex=True, veces=1)
    archivos["word/styles.xml"] = estilos.encode("utf-8")

    pie = ('<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
           '<w:ftr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">'
           '<w:p><w:pPr><w:pBdr><w:top w:val="single" w:sz="4" w:space="4" w:color="A6A6A6"/></w:pBdr>'
           '<w:jc w:val="center"/></w:pPr>'
           '<w:r><w:rPr><w:sz w:val="16"/></w:rPr><w:t xml:space="preserve">SAD · Banco de Preguntas Saber Pro · v0.3.0 (Sprint 3) · Página </w:t></w:r>'
           '<w:fldSimple w:instr=" PAGE "><w:r><w:rPr><w:sz w:val="16"/></w:rPr><w:t>1</w:t></w:r></w:fldSimple>'
           '<w:r><w:rPr><w:sz w:val="16"/></w:rPr><w:t xml:space="preserve"> de </w:t></w:r>'
           '<w:fldSimple w:instr=" NUMPAGES "><w:r><w:rPr><w:sz w:val="16"/></w:rPr><w:t>1</w:t></w:r></w:fldSimple>'
           '</w:p></w:ftr>')
    archivos["word/footer1.xml"] = pie.encode("utf-8")

    tipos = archivos["[Content_Types].xml"].decode("utf-8")
    tipos = tipos.replace("</Types>", '<Override PartName="/word/footer1.xml" ContentType='
                          '"application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml"/></Types>')
    archivos["[Content_Types].xml"] = tipos.encode("utf-8")
    rels = archivos["word/_rels/document.xml.rels"].decode("utf-8")
    rels = rels.replace("</Relationships>", '<Relationship Id="rIdPie1" Type="http://schemas.openxmlformats.org/'
                        'officeDocument/2006/relationships/footer" Target="footer1.xml"/></Relationships>')
    archivos["word/_rels/document.xml.rels"] = rels.encode("utf-8")

    documento = archivos["word/document.xml"].decode("utf-8")
    seccion = ('<w:sectPr><w:footerReference w:type="default" r:id="rIdPie1"/>'
               f'<w:pgSz w:w="{PAGINA_ANCHO}" w:h="{PAGINA_ALTO}"/>'
               f'<w:pgMar w:top="{MARGEN}" w:right="{MARGEN}" w:bottom="{MARGEN}" w:left="{MARGEN}" '
               'w:header="567" w:footer="567" w:gutter="0"/></w:sectPr>')
    # El de pandoc es un <w:sectPr /> vacío y autocerrado; se acepta también la forma con contenido.
    documento, n = re.subn(r"<w:sectPr\s*/>|<w:sectPr[ >].*?</w:sectPr>", seccion, documento, count=1, flags=re.S)
    if n != 1:
        sys.exit("reference.docx de pandoc cambió: no encontré <w:sectPr> en document.xml")
    if "xmlns:r=" not in documento:
        documento = documento.replace("<w:document ", '<w:document xmlns:r="http://schemas.openxmlformats.org/'
                                      'officeDocument/2006/relationships" ', 1)
    archivos["word/document.xml"] = documento.encode("utf-8")

    with zipfile.ZipFile(destino, "w", zipfile.ZIP_DEFLATED) as salida:
        for nombre, datos in archivos.items():
            salida.writestr(nombre, datos)


# --------------------------------------------------------------------------- conversión

def a_docx(md: str, destino: Path, referencia: Path, tmp: Path) -> None:
    fuente = tmp / "sad.md"
    fuente.write_text(md, encoding="utf-8")
    subprocess.run(["pandoc", str(fuente), "-f", "markdown+pipe_tables+raw_attribute+fenced_divs",
                    "--columns=20", f"--resource-path={DIAGRAMAS}", f"--reference-doc={referencia}",
                    "-o", str(destino)], check=True)
    posprocesar_docx(destino)


def posprocesar_docx(docx: Path) -> None:
    """Ajustes que pandoc no permite: ids del pie en las secciones horizontales y filas indivisibles
    (una fila de tabla no se parte entre dos páginas)."""
    with zipfile.ZipFile(docx) as z:
        archivos = {n: z.read(n) for n in z.namelist()}
    xml = archivos["word/document.xml"].decode("utf-8")
    # Pandoc renumera las relaciones: los <w:sectPr> que insertamos a mano apuntan al pie con un id
    # provisional (rIdPie1) y hay que cambiarlo por el id que tiene ahora el pie en el documento.
    rels = archivos["word/_rels/document.xml.rels"].decode("utf-8")
    pie = re.search(r'<Relationship Id="([^"]+)"[^>]*Target="footer1\.xml"', rels)
    if pie is None:
        sys.exit("No encontré la relación del pie de página en el DOCX generado")
    xml = xml.replace('r:id="rIdPie1"', f'r:id="{pie.group(1)}"')
    xml = re.sub(r"<w:trPr>", "<w:trPr><w:cantSplit />", xml)
    xml = re.sub(r"<w:tr>(?!\s*<w:trPr>)", "<w:tr><w:trPr><w:cantSplit /></w:trPr>", xml)
    archivos["word/document.xml"] = xml.encode("utf-8")
    with zipfile.ZipFile(docx, "w", zipfile.ZIP_DEFLATED) as z:
        for nombre, datos in archivos.items():
            z.writestr(nombre, datos)


def a_pdf(docx: Path, tmp: Path) -> Path:
    perfil = tmp / "perfil-lo"
    subprocess.run(["soffice", f"-env:UserInstallation=file://{perfil}", "--headless", "--convert-to", "pdf",
                    "--outdir", str(tmp), str(docx)], check=True, capture_output=True)
    return tmp / (docx.stem + ".pdf")


def paginas_de_titulos(pdf: Path, titulos: list[tuple[int, str]]) -> dict[str, int]:
    """Página (absoluta, la portada es la 1) en la que cae cada título, buscándolo en orden."""
    n = int(re.search(r"Pages:\s+(\d+)", subprocess.run(["pdfinfo", str(pdf)], check=True,
                                                          capture_output=True, text=True).stdout).group(1))
    texto = {p: subprocess.run(["pdftotext", "-layout", "-f", str(p), "-l", str(p), str(pdf), "-"],
                               check=True, capture_output=True, text=True).stdout for p in range(1, n + 1)}
    resultado: dict[str, int] = {}
    actual = 2
    for _, titulo in titulos:
        buscado = _normalizar(titulo)
        for p in range(actual, n + 1):
            lineas = [_normalizar(l) for l in texto[p].splitlines()]
            if any(l == buscado or (len(l) >= 25 and buscado.startswith(l) and not l[-1].isdigit()) for l in lineas):
                resultado[titulo] = p
                actual = p
                break
        else:
            sys.exit(f"No encontré el título «{titulo}» en el PDF (a partir de la página {actual})")
    return resultado


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--solo-markdown", action="store_true", help="imprime el Markdown ensamblado y termina")
    args = ap.parse_args()

    for herramienta in ("pandoc", "soffice", "pdftotext", "pdfinfo"):
        if shutil.which(herramienta) is None:
            sys.exit(f"Falta la herramienta «{herramienta}» en el PATH")

    ensamblado = ensamblar()
    titulos = encabezados(ensamblado)
    if args.solo_markdown:
        print(ponderar_tablas(ensamblado.replace("<!-- TOC -->", bloque_toc(titulos, None))))
        return

    with tempfile.TemporaryDirectory(prefix="generar-sad-") as t:
        tmp = Path(t)
        referencia = tmp / "referencia.docx"
        crear_reference_docx(referencia, tmp)

        paginas: dict[str, int] | None = None
        for intento in range(1, 4):
            md = ensamblado.replace("<!-- TOC -->", bloque_toc(titulos, paginas))
            md = dimensionar_figuras(ponderar_tablas(md))
            docx = tmp / f"{NOMBRE}.docx"
            a_docx(md, docx, referencia, tmp)
            pdf = a_pdf(docx, tmp)
            nuevas = paginas_de_titulos(pdf, titulos)
            print(f"Pasada {intento}: {len(nuevas)} títulos ubicados")
            if nuevas == paginas:
                break
            paginas = nuevas
        else:
            sys.exit("Los números de página no se estabilizaron en 3 pasadas")

        SALIDA.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(docx, SALIDA / f"{NOMBRE}.docx")
        shutil.copyfile(pdf, SALIDA / f"{NOMBRE}.pdf")
    print(f"Generado en {SALIDA.relative_to(RAIZ)}/{NOMBRE}.{{docx,pdf}}")


if __name__ == "__main__":
    main()
