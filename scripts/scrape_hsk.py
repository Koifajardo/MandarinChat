#!/usr/bin/env python3
"""
Scraper for HSK vocabulary from hsk.academy (Spanish version).
Extracts: simplified, traditional, pinyin, and Spanish translation.
Generates JSON files for each HSK level (1-6).
"""

import json
import re
import urllib.request
from html.parser import HTMLParser


class HSKParser(HTMLParser):
    """Parse HSK vocabulary page to extract word data."""

    def __init__(self):
        super().__init__()
        self.words = []
        self.in_word_list = False
        self.in_word_entry = False
        self.in_hanzi_link = False
        self.in_translation = False
        self.current_word = {}
        self.current_text = ""
        self.capture_translation = False
        self.translation_text = ""
        self.in_word_list_section = False
        self.word_list_depth = 0

    def handle_starttag(self, tag, attrs):
        attrs_dict = dict(attrs)
        cls = attrs_dict.get("class", "")
        href = attrs_dict.get("href", "")

        # Detect the word list section (after the tiles)
        if tag == "h2" and "Lista de palabras" in str(attrs):
            self.in_word_list_section = True

        # Detect individual word entries - they are links to /es/words/CHARACTER
        if tag == "a" and "/es/words/" in href:
            self.in_word_entry = True
            self.current_word = {}
            self.current_text = ""

        # Detect translation paragraphs after word links
        if tag == "p" and self.in_word_entry:
            self.capture_translation = True
            self.translation_text = ""

    def handle_endtag(self, tag):
        if tag == "a" and self.in_word_entry:
            # Parse the hanzi and pinyin from the link text
            text = self.current_text.strip()
            lines = [l.strip() for l in text.split("\n") if l.strip()]
            if len(lines) >= 2:
                self.current_word["hanzi"] = lines[0]
                self.current_word["pinyin"] = lines[1]
            self.in_word_entry = False
            self.current_text = ""

        if tag == "p" and self.capture_translation:
            translation = self.translation_text.strip()
            if translation and self.current_word.get("hanzi"):
                self.current_word["translation_es"] = translation
                self.words.append(self.current_word)
                self.current_word = {}
            self.capture_translation = False
            self.translation_text = ""

    def handle_data(self, data):
        if self.in_word_entry:
            self.current_text += data
        if self.capture_translation:
            self.translation_text += data


class HSKTileParser(HTMLParser):
    """Parse the tile section to extract simplified, traditional, pinyin."""

    def __init__(self):
        super().__init__()
        self.tiles = []
        self.in_tile = False
        self.current_tile = {}
        self.current_class = ""
        self.current_text = ""
        self.in_simplified = False
        self.in_traditional = False
        self.in_pinyin = False

    def handle_starttag(self, tag, attrs):
        attrs_dict = dict(attrs)
        cls = attrs_dict.get("class", "")

        if tag == "button" and "hsk-tile" in cls:
            self.in_tile = True
            self.current_tile = {}

        if tag == "span" and self.in_tile:
            if "hsk-simplified" in cls:
                self.in_simplified = True
                self.current_text = ""
            elif "hsk-traditional" in cls:
                self.in_traditional = True
                self.current_text = ""
            elif "hsk-pinyin" in cls:
                self.in_pinyin = True
                self.current_text = ""

    def handle_endtag(self, tag):
        if tag == "span":
            if self.in_simplified:
                self.current_tile["simplified"] = self.current_text.strip()
                self.in_simplified = False
            elif self.in_traditional:
                self.current_tile["traditional"] = self.current_text.strip()
                self.in_traditional = False
            elif self.in_pinyin:
                self.current_tile["pinyin"] = self.current_text.strip()
                self.in_pinyin = False

        if tag == "button" and self.in_tile:
            if self.current_tile.get("simplified"):
                self.tiles.append(self.current_tile)
            self.in_tile = False

    def handle_data(self, data):
        if self.in_simplified or self.in_traditional or self.in_pinyin:
            self.current_text += data


def fetch_page(url):
    """Fetch a web page and return its content."""
    req = urllib.request.Request(url, headers={
        "User-Agent": "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36"
    })
    with urllib.request.urlopen(req, timeout=30) as response:
        return response.read().decode("utf-8")


def parse_tiles(html):
    """Extract tiles (simplified, traditional, pinyin) from HTML."""
    parser = HSKTileParser()
    parser.feed(html)
    return parser.tiles


def parse_word_list(html):
    """Extract word list with translations from HTML."""
    # The word list section has links to /es/words/ followed by translation text
    words = []

    # Find the word list section
    word_list_match = re.search(
        r'Lista de palabras HSK.*?(?=<h2|</section|$)',
        html, re.DOTALL
    )
    if not word_list_match:
        return words

    section = word_list_match.group(0)

    # Pattern: <a href="/es/words/CHARACTER">...\nHANZI\nPINYIN\n...</a>\n\nTRANSLATION
    pattern = re.compile(
        r'<a[^>]*href="/es/words/[^"]*"[^>]*>\s*'
        r'(?:<[^>]*>\s*)*'
        r'([\u4e00-\u9fff\u3400-\u4dbf]+)'  # hanzi
        r'\s*'
        r'(?:<[^>]*>\s*)*'
        r'([\u4e00-\u9fff\u3400-\u9fff\u00c0-\u024f\s]+)'  # pinyin (with diacritics)
        r'\s*'
        r'(?:<[^>]*>\s*)*'
        r'</a>'
        r'\s*'
        r'(?:<[^>]*>\s*)*'
        r'([\s\S]*?)'  # translation
        r'(?=<a[^>]*href="/es/words/|</div|<h2|$)',
        re.DOTALL
    )

    for match in pattern.finditer(section):
        hanzi = match.group(1).strip()
        pinyin = match.group(2).strip()
        translation_raw = match.group(3).strip()

        # Clean translation - remove HTML tags
        translation = re.sub(r'<[^>]+>', '', translation_raw).strip()
        # Take only the first line of translation
        translation = translation.split('\n')[0].strip()

        if hanzi and pinyin:
            words.append({
                "hanzi": hanzi,
                "pinyin": pinyin,
                "translation_es": translation
            })

    return words


def parse_word_list_v2(html):
    """Parse the table-based word list with translations."""
    words = []

    # Extract all table rows
    rows = re.findall(r'<tr>(.*?)</tr>', html, re.DOTALL)

    for row in rows:
        # Extract link content (hanzi + pinyin)
        link_match = re.search(r'<a\s+href="/es/words/[^"]*"[^>]*>(.*?)</a>', row, re.DOTALL)
        # Extract translation from second <td>
        td_match = re.search(r'</a>\s*</td>\s*<td>(.*?)</td>', row, re.DOTALL)

        if not link_match or not td_match:
            continue

        # Parse hanzi and pinyin from link content
        link_content = link_match.group(1)
        parts = re.sub(r'<[^>]+>', '\n', link_content).split('\n')
        parts = [p.strip() for p in parts if p.strip()]

        if len(parts) < 2:
            continue

        hanzi = parts[0]
        pinyin = parts[1].strip()

        # Clean translation - remove any remaining HTML and trim
        translation = re.sub(r'<[^>]+>', '', td_match.group(1)).strip()
        # Remove trailing semicolons
        translation = translation.rstrip(';').strip()

        if hanzi and pinyin and re.search(r'[\u4e00-\u9fff]', hanzi):
            words.append({
                "hanzi": hanzi,
                "pinyin": pinyin,
                "translation_es": translation
            })

    return words


def create_hsk_json(level, tiles, word_list):
    """Create JSON structure for an HSK level."""
    # Merge tiles with word translations
    # Tiles give us: simplified, traditional, pinyin
    # Word list gives us: hanzi, pinyin, translation_es

    # Build lookup from word list by hanzi
    translation_lookup = {}
    for w in word_list:
        key = w["hanzi"].strip()
        translation_lookup[key] = w["translation_es"]

    entries = []
    for tile in tiles:
        simplified = tile.get("simplified", "").strip()
        traditional = tile.get("traditional", "").strip()
        pinyin = tile.get("pinyin", "").strip()

        # Get translation
        translation_es = translation_lookup.get(simplified, "")

        entry = {
            "simplified": simplified,
            "traditional": traditional,
            "pinyin": pinyin,
            "translation": {
                "es": translation_es,
                "en": ""  # Placeholder for English translation
            }
        }
        entries.append(entry)

    return {
        "level": level,
        "level_name": f"HSK {level}",
        "source": "hsk.academy",
        "count": len(entries),
        "words": entries
    }


def main():
    base_url = "https://hsk.academy/es/hsk-{level}-vocabulary-list"
    output_dir = "/home/fajardo/Proyectos/MandarinChat/app/src/main/assets/hsk"

    import os
    os.makedirs(output_dir, exist_ok=True)

    for level in range(1, 7):
        print(f"\n{'='*50}")
        print(f"Processing HSK {level}...")
        print(f"{'='*50}")

        url = base_url.format(level=level)
        print(f"Fetching: {url}")

        try:
            html = fetch_page(url)
            print(f"  Fetched {len(html)} bytes")

            # Parse tiles
            tiles = parse_tiles(html)
            print(f"  Found {len(tiles)} tiles")

            # Parse word list with translations
            word_list = parse_word_list_v2(html)
            print(f"  Found {len(word_list)} words with translations")

            # Create JSON
            hsk_data = create_hsk_json(level, tiles, word_list)

            # Save to file
            output_file = os.path.join(output_dir, f"hsk{level}.json")
            with open(output_file, "w", encoding="utf-8") as f:
                json.dump(hsk_data, f, ensure_ascii=False, indent=2)

            print(f"  Saved to: {output_file}")

            # Show sample
            if hsk_data["words"]:
                sample = hsk_data["words"][0]
                print(f"  Sample: {sample['simplified']} ({sample['pinyin']}) = {sample['translation']['es']}")

        except Exception as e:
            print(f"  ERROR: {e}")
            import traceback
            traceback.print_exc()

    print(f"\n{'='*50}")
    print("Done! All HSK levels processed.")
    print(f"{'='*50}")


if __name__ == "__main__":
    main()
