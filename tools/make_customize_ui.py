"""0.3.61: builds Customize.ui with round colour swatches and a live pogo preview.

Run from the project root: python3 tools/make_customize_ui.py
Writes Common/UI/Custom/PogoJump/Customize.ui and Circle.png (the one mask all swatches use).
"""
import colorsys

UI = "src/main/resources/Common/UI/Custom/PogoJump/"
BODY = [("Black", "252525"), ("Blue", "377bd6"), ("Brown", "865632"), ("Charcoal", "45474e"), ("Cream", "e8d6ac"),
        ("Green", "438952"), ("Grey", "898e95"), ("Lime", "a5c942"), ("Orange", "e78235"), ("Pink", "e783b4"),
        ("Purple", "9258c4"), ("Red", "bd4043"), ("Turquoise", "36aaa9"), ("White", "e7e7e7"), ("Yellow", "e5c34a")]
HANDLE = [("Blue", "377bd6"), ("Green", "438952"), ("Grey", "898e95"), ("Orange", "e78235"),
          ("Pink", "e783b4"), ("Purple", "9258c4"), ("Red", "bd4043"), ("Yellow", "e5c34a")]
LIGHT = [("Amber", "e5a839"), ("Blue", "377bd6"), ("Green", "438952"), ("Purple", "9258c4"), ("Red", "bd4043"), ("White", "f2f2f2")]   # 0.4.43: White = white light only (same order as PogoColors.LIGHT_SWATCHES)

def shade(hexcol, light=1.0, sat=1.0):
    r, g, b = (int(hexcol[i:i + 2], 16) / 255 for i in (0, 2, 4))
    h, l, s = colorsys.rgb_to_hls(r, g, b)
    r, g, b = colorsys.hls_to_rgb(h, max(0, min(1, l * light)), max(0, min(1, s * sat)))
    return "#%02x%02x%02x" % (round(r * 255), round(g * 255), round(b * 255))

SW, RING = 40, 48   # swatch and selection-ring diameters

def swatch(part, i, name, col, ind):
    pad = " " * ind
    off = (RING - SW) // 2
    hover = shade(col, 1.18 if col not in ("252525",) else 1.6)
    press = shade(col, 0.82)
    off_col = shade(col, 0.55, 0.12)   # greyed out: desaturated and dark
    return (f'{pad}Group {{\n'
            f'{pad}  Anchor: (Width: {RING}, Height: {RING});\n'
            f'{pad}  LayoutMode: Full;\n'
            f'{pad}  Group #Ring{part}{i} {{\n'
            f'{pad}    Anchor: (Width: {RING}, Height: {RING}, Left: 0, Top: 0);\n'
            f'{pad}    MaskTexturePath: "Circle.png";\n'
            f'{pad}    Background: #ebd39b;\n'
            f'{pad}    Visible: false;\n'
            f'{pad}  }}\n'
            f'{pad}  Group {{\n'
            f'{pad}    Anchor: (Width: {SW + 4}, Height: {SW + 4}, Left: {off - 2}, Top: {off - 2});\n'
            f'{pad}    MaskTexturePath: "Circle.png";\n'
            f'{pad}    Background: #0d1822;\n'
            f'{pad}  }}\n'
            f'{pad}  Button #Color{part}{i} {{\n'
            f'{pad}    Anchor: (Width: {SW}, Height: {SW}, Left: {off}, Top: {off});\n'
            f'{pad}    MaskTexturePath: "Circle.png";\n'
            f'{pad}    TooltipText: "{name}";\n'
            f'{pad}    Style: (Default: (Background: #{col}), Hovered: (Background: {hover}), '
            f'Pressed: (Background: {press}), Disabled: (Background: {off_col}));\n'
            f'{pad}  }}\n'
            f'{pad}}}\n')

def row(part, items, start, ind):
    pad = " " * ind
    out = f'{pad}Group {{\n{pad}  Anchor: (Height: {RING + 6});\n{pad}  LayoutMode: Left;\n'
    for k, (name, col) in enumerate(items):
        if k: out += f'{pad}  Group {{ Anchor: (Width: 10); }}\n'
        out += swatch(part, start + k, name, col, ind + 2)
    return out + f'{pad}}}\n'

def section(title, part, colours, per_row, ind):
    pad = " " * ind
    out = f'{pad}Label {{ Anchor: (Height: 26); Text: "{title}"; Style: (FontSize: 16, TextColor: #d4ba81, RenderBold: true, VerticalAlignment: Center); }}\n'
    for s in range(0, len(colours), per_row):
        out += row(part, colours[s:s + per_row], s, ind)
    return out + f'{pad}Group {{ Anchor: (Height: 8); }}\n'

# 0.3.75: trails (same order as PogoTrails.ALL). 0.4.39: 15 more.
TRAILS = ["none", "xmas", "candy_cane", "stars", "gingerbread", "snowman", "reindeer", "santa", "elf", "present", "tree",
          "fireflies", "flames", "water", "aurora", "leaves", "lightning", "bubbles", "blossom", "frost", "slime",
          "void", "confetti", "hearts", "rainbow", "butterflies"]
# 0.4.39: drops (same order as PogoDrops.ALL)
DROPS = ["none", "presents", "holiday", "baubles", "tree", "snow"]
CW, CH = 166, 128

def card(kind, folder, i, cid, ind, cw=CW, bw=146):
    """0.3.75 trail card; 0.4.39 also drop cards. The price / OWNED tag sits on the picture's top-right
    corner so the name gets the card's full width."""
    pad = " " * ind
    return (f'{pad}Group {{\n'
            f'{pad}  Anchor: (Width: {cw}, Height: {CH});\n'
            f'{pad}  LayoutMode: Full;\n'
            f'{pad}  Group #{kind}Sel{i} {{ Anchor: (Width: {cw}, Height: {CH}, Left: 0, Top: 0); Background: #ebd39b; Visible: false; }}\n'
            f'{pad}  Group {{\n'
            f'{pad}    Anchor: (Width: {cw - 4}, Height: {CH - 4}, Left: 2, Top: 2);\n'
            f'{pad}    LayoutMode: Top;\n'
            f'{pad}    Background: #203141;\n'
            f'{pad}    Group {{\n'
            f'{pad}      Anchor: (Height: 54);\n'
            f'{pad}      LayoutMode: Left;\n'
            f'{pad}      Background: "{folder}/{cid}.png";\n'
            f'{pad}      Group {{ FlexWeight: 1; }}\n'
            f'{pad}      Group {{\n'
            f'{pad}        Anchor: (Width: 72, Height: 17);\n'
            f'{pad}        LayoutMode: Top;\n'
            f'{pad}        Background: #101b28;\n'
            f'{pad}        Label #{kind}Status{i} {{ Anchor: (Height: 17); Text: ""; Style: (FontSize: 11, TextColor: #ebd39b, RenderBold: true, HorizontalAlignment: Center, VerticalAlignment: Center); }}\n'
            f'{pad}      }}\n'
            f'{pad}    }}\n'
            f'{pad}    Group {{\n'
            f'{pad}      Anchor: (Height: 26);\n'
            f'{pad}      LayoutMode: Left;\n'
            f'{pad}      Padding: (Horizontal: 8);\n'
            f'{pad}      Label #{kind}Name{i} {{ FlexWeight: 1; Text: "{kind}"; Style: (FontSize: 14, TextColor: #e2e8ef, RenderBold: true, VerticalAlignment: Center); }}\n'
            f'{pad}    }}\n'
            f'{pad}    Group {{\n'
            f'{pad}      Anchor: (Height: 40);\n'
            f'{pad}      LayoutMode: MiddleCenter;\n'
            f'{pad}      TextButton #{kind}Act{i} {{ Anchor: (Width: {bw}, Height: 32); Text: "Equip"; Style: $C.@DefaultTextButtonStyle; }}\n'
            f'{pad}    }}\n'
            f'{pad}  }}\n'
            f'{pad}}}\n')

def cards(title, hint, kind, folder, ids, ind):
    pad = " " * ind
    out = f'{pad}Label {{ Anchor: (Height: 26); Text: "{title}"; Style: (FontSize: 16, TextColor: #d4ba81, RenderBold: true, VerticalAlignment: Center); }}\n'
    out += f'{pad}Label {{ Anchor: (Height: 18); Text: "{hint}"; Style: (FontSize: 12, TextColor: #95a8b8, VerticalAlignment: Center); }}\n'
    out += f'{pad}Group {{ Anchor: (Height: 4); }}\n'
    for r in range(0, len(ids), 3):
        out += f'{pad}Group {{\n{pad}  Anchor: (Height: {CH + 8});\n{pad}  LayoutMode: Left;\n'
        for k in range(min(3, len(ids) - r)):   # 0.4.24: the last row can be short
            if k: out += f'{pad}  Group {{ Anchor: (Width: 8); }}\n'
            out += card(kind, folder, r + k, ids[r + k], ind + 2)
        out += f'{pad}}}\n'
    return out

def trails(ind):
    return cards("TRAILS", "Works with any skin or custom colors. Buy with coins.", "Trail", "Trails", TRAILS, ind)

# 0.4.41: sounds (same order as PogoSoundShop.ALL)
SOUNDS = ["boing", "classic_boost", "festive_boost", "jingle", "sleigh", "crunch", "snow_crunch", "elf_bell", "hohoho",
          "hooves", "tree_sounds", "tree_hit", "gift_box", "gift_boost",
          "twinkle", "fire", "splash", "sparkle", "rustle", "zap", "pop", "tinkle", "slime", "void", "party", "squeak",
          "rainbow", "flutter", "surprise", "snort", "coin_drop", "glass_ping"]
SH = 92

def sound_card(i, ind):
    pad = " " * ind
    return (f'{pad}Group {{\n'
            f'{pad}  Anchor: (Width: {CW}, Height: {SH});\n'
            f'{pad}  LayoutMode: Top;\n'
            f'{pad}  Background: #203141;\n'
            f'{pad}  Padding: (Horizontal: 8);\n'
            f'{pad}  Label #SoundName{i} {{ Anchor: (Height: 26); Text: "Sound"; Style: (FontSize: 14, TextColor: #e2e8ef, RenderBold: true, VerticalAlignment: Center); }}\n'
            f'{pad}  Label #SoundStatus{i} {{ Anchor: (Height: 18); Text: ""; Style: (FontSize: 11, TextColor: #ebd39b, RenderBold: true, VerticalAlignment: Center); }}\n'
            f'{pad}  Group {{\n'
            f'{pad}    Anchor: (Height: 40);\n'
            f'{pad}    LayoutMode: Left;\n'
            f'{pad}    TextButton #SoundPlay{i} {{ Anchor: (Width: 70, Height: 30); Text: "Play"; Style: $C.@DefaultTextButtonStyle; }}\n'
            f'{pad}    Group {{ Anchor: (Width: 6); }}\n'
            f'{pad}    TextButton #SoundBuy{i} {{ Anchor: (Width: 70, Height: 30); Text: "Buy"; Style: $C.@DefaultTextButtonStyle; }}\n'
            f'{pad}  }}\n'
            f'{pad}}}\n')

def slot_box(name, title, ind):
    pad = " " * ind
    return (f'{pad}Group {{\n'
            f'{pad}  Anchor: (Width: 253, Height: 56);\n'
            f'{pad}  LayoutMode: Top;\n'
            f'{pad}  Label {{ Anchor: (Height: 20); Text: "{title}"; Style: (FontSize: 13, TextColor: #d4ba81, RenderBold: true, VerticalAlignment: Center); }}\n'
            f'{pad}  DropdownBox #{name} {{\n'
            f'{pad}    Anchor: (Width: 253, Height: 32);\n'
            f'{pad}    Style: $C.@DefaultDropdownBoxStyle;\n'
            f'{pad}    Value: "off";\n'
            f'{pad}    DropdownEntry {{ Value: "off"; Text: "Disabled"; }}\n'
            f'{pad}  }}\n'
            f'{pad}}}\n')

def sounds(ind):
    pad = " " * ind
    out = f'{pad}Group {{ Anchor: (Height: 8); }}\n'
    out += f'{pad}Label {{ Anchor: (Height: 26); Text: "SOUNDS"; Style: (FontSize: 16, TextColor: #d4ba81, RenderBold: true, VerticalAlignment: Center); }}\n'
    out += f'{pad}Label {{ Anchor: (Height: 18); Text: "Pick any sound you own for each slot. Landing plays when you touch down."; Style: (FontSize: 12, TextColor: #95a8b8, VerticalAlignment: Center); }}\n'
    out += f'{pad}Group {{ Anchor: (Height: 4); }}\n'
    # two per row; the game's @DropdownBox template forces 330 wide, so these are plain DropdownBoxes
    for a, b in ((("SoundBounce", "BOUNCE SOUND"), ("SoundBoost", "BOOST SOUND")), (("SoundExtra", "EXTRA SOUND"), ("SoundSprint", "SPRINT SOUND"))):
        out += f'{pad}Group {{\n{pad}  Anchor: (Height: 60);\n{pad}  LayoutMode: Left;\n'
        out += slot_box(*a, ind + 2) + f'{pad}  Group {{ Anchor: (Width: 8); }}\n' + slot_box(*b, ind + 2)
        out += f'{pad}}}\n'
    # 0.4.46: the Landing slot (plays when you touch down)
    out += f'{pad}Group {{\n{pad}  Anchor: (Height: 60);\n{pad}  LayoutMode: Left;\n'
    out += slot_box("SoundLand", "LANDING SOUND", ind + 2) + f'{pad}}}\n'
    out += f'{pad}Group {{ Anchor: (Height: 6); }}\n'
    for r in range(0, len(SOUNDS), 3):
        out += f'{pad}Group {{\n{pad}  Anchor: (Height: {SH + 8});\n{pad}  LayoutMode: Left;\n'
        for k in range(min(3, len(SOUNDS) - r)):
            if k: out += f'{pad}  Group {{ Anchor: (Width: 8); }}\n'
            out += sound_card(r + k, ind + 2)
        out += f'{pad}}}\n'
    return out

def drops(ind):
    pad = " " * ind
    return (f'{pad}Group {{ Anchor: (Height: 8); }}\n'
            + cards("DROPS", "Things your pogo leaves on the ground when you bounce. Mix with any trail.",
                    "Drop", "Drops", DROPS, ind))

# 0.4.52: addons (same order as PogoAddons.ALL)
ADDONS = ["return_to_sender", "pogo_glider"]
AW = 253   # addon card width: two per row, as wide as the sound dropdowns

def addons(ind):
    pad = " " * ind
    out = f'{pad}Group {{ Anchor: (Height: 8); }}\n'
    out += f'{pad}Label {{ Anchor: (Height: 26); Text: "ADDONS"; Style: (FontSize: 16, TextColor: #d4ba81, RenderBold: true, VerticalAlignment: Center); }}\n'
    out += f'{pad}Label {{ Anchor: (Height: 18); Text: "Gameplay helpers. Buy once, then turn them on or off."; Style: (FontSize: 12, TextColor: #95a8b8, VerticalAlignment: Center); }}\n'
    out += f'{pad}Group {{ Anchor: (Height: 4); }}\n'
    # 0.4.52: addon cards are wider than trail cards (two per row), so the picture isn't under the price tag
    for r in range(0, len(ADDONS), 2):
        out += f'{pad}Group {{\n{pad}  Anchor: (Height: {CH + 8});\n{pad}  LayoutMode: Left;\n'
        for k in range(min(2, len(ADDONS) - r)):
            if k: out += f'{pad}  Group {{ Anchor: (Width: 8); }}\n'
            out += card("Addon", "Addons", r + k, ADDONS[r + k], ind + 2, cw=AW, bw=AW - 20)
        out += f'{pad}}}\n'

    for text in ("Return to Sender: a pogo you rode and got off flies back to your inventory after 1 minute, "
                 "or when you are 200 blocks away. Full inventory: it goes to the last chest you opened. "
                 "Pogos you only placed are left alone.",
                 "Pogo > Glider: with a glider in your inventory, double tap Space in the air (2+ blocks up) "
                 "to jump off the pogo onto your glider. The pogo goes in your inventory."):
        out += (f'{pad}Label {{ Anchor: (Height: 52); Text: "{text}"; '
                f'Style: (FontSize: 12, TextColor: #95a8b8, Wrap: true, VerticalAlignment: Start); }}\n')
    return out

HEAD = open(UI + "Customize.ui").read().split('      Group { Anchor: (Height: 10); }\n', 1)[0]
body = HEAD + '''      Group { Anchor: (Height: 10); }
      Group {
        FlexWeight: 1;
        LayoutMode: Left;
        Group {
          Anchor: (Width: 320);
          LayoutMode: Top;
          Background: #152638;
          Padding: (Full: 8);
          Label {
            Anchor: (Height: 24);
            Text: "SELECTED COLORS";
            Style: (FontSize: 14, TextColor: #d4ba81, HorizontalAlignment: Center, VerticalAlignment: Center, RenderBold: true);
          }
          Label #ColorSelection {
            Anchor: (Height: 26);
            Text: "Red / Grey / Amber";
            Style: (FontSize: 15, TextColor: #ebd39b, HorizontalAlignment: Center, VerticalAlignment: Center, RenderBold: true);
          }
          Group {
            FlexWeight: 1;
            LayoutMode: Full;
            ItemPreviewComponent #ColorPreview {
              Anchor: (Width: 300, Height: 170, Top: 0, Left: 2);
              ItemScale: 0.27;
              ItemId: "PogoStick_Skin_Custom_Red_Grey_Amber";
            }
          }
          Label {
            Anchor: (Height: 20);
            Text: "PRESETS";
            Style: (FontSize: 13, TextColor: #d4ba81, HorizontalAlignment: Center, VerticalAlignment: Center, RenderBold: true);
          }
          DropdownBox #Preset {
            Anchor: (Width: 304, Height: 32);
            Style: $C.@DefaultDropdownBoxStyle;
            Value: "0";
            DropdownEntry { Value: "0"; Text: "Empty"; }
          }
          Group { Anchor: (Height: 4); }
          Group {
            Anchor: (Height: 30);
            LayoutMode: Left;
            TextButton #PresetLoad { Anchor: (Width: 98, Height: 30); Text: "Load"; Style: $C.@DefaultTextButtonStyle; }
            Group { Anchor: (Width: 5); }
            TextButton #PresetSave { Anchor: (Width: 98, Height: 30); Text: "Save"; Style: $C.@DefaultTextButtonStyle; }
            Group { Anchor: (Width: 5); }
            TextButton #PresetDelete { Anchor: (Width: 98, Height: 30); Text: "Delete"; Style: $C.@DefaultTextButtonStyle; }
          }
          Group { Anchor: (Height: 6); }
          Label {
            Anchor: (Height: 20);
            Text: "FLIP STYLE";
            Style: (FontSize: 13, TextColor: #d4ba81, HorizontalAlignment: Center, VerticalAlignment: Center, RenderBold: true);
          }
          DropdownBox #FlipStyle {
            Anchor: (Width: 304, Height: 32);
            Style: $C.@DefaultDropdownBoxStyle;
            Value: "0";
            DropdownEntry { Value: "0"; Text: "Smooth"; }
            DropdownEntry { Value: "1"; Text: "Manual"; }
            DropdownEntry { Value: "2"; Text: "Momentum"; }
            DropdownEntry { Value: "3"; Text: "Classic"; }
          }
          Group { Anchor: (Height: 10); }
          TextButton #ApplyColors {
            Anchor: (Height: 38);
            Text: "Apply Colors";
            Style: $C.@DefaultTextButtonStyle;
          }
          Group { Anchor: (Height: 5); }
          TextButton #ResetColors {
            Anchor: (Height: 32);
            Text: "Reset to Standard";
            Style: $C.@DefaultTextButtonStyle;
          }
          Group { Anchor: (Height: 5); }
          TextButton #CrownToggle {
            Anchor: (Height: 32);
            Text: "Record Crown: On";
            Style: $C.@DefaultTextButtonStyle;
          }
          Group { Anchor: (Height: 5); }
          TextButton #TrailToggle {
            Anchor: (Height: 32);
            Text: "Continuous Trail: Off";
            Style: $C.@DefaultTextButtonStyle;
          }
        }
        Group { Anchor: (Width: 12); }
        Group {
          FlexWeight: 1;
          LayoutMode: TopScrolling;
          ScrollbarStyle: $C.@DefaultScrollbarStyle;
          Padding: (Horizontal: 14, Vertical: 8);
'''
body += section("BODY", "Body", BODY, 8, 10)
body += section("HANDLES", "Handle", HANDLE, 8, 10)
body += section("LIGHT", "Light", LIGHT, 8, 10)
body += trails(10)
body += drops(10)
body += addons(10)
body += sounds(10)
body += '''        }
      }
      Group { Anchor: (Height: 6); }
      Label { Anchor: (Height: 20); Text: "ESC to close"; Style: (FontSize: 12, TextColor: #95a8b8, HorizontalAlignment: Center, VerticalAlignment: Center); }
    }
  }
}
'''
open(UI + "Customize.ui", "w").write(body)

print("Customize.ui written (Circle.png and the icons are DEL's own art, not generated)")
