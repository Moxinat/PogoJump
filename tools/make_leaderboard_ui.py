"""0.3.75: leaderboard layout from the mockup - YOUR RECORDS cards on the left (click one to show
its board), the board on the right; gold / silver / bronze rows with a crown and medal icons.
Run from the project root: python3 tools/make_leaderboard_ui.py
"""
UI = "src/main/resources/Common/UI/Custom/PogoJump/"

def icon(path, size=20, box=24, h=26):
    return (f'Group {{ Anchor: (Width: {box}, Height: {h}); LayoutMode: MiddleCenter; '
            f'Group {{ Anchor: (Width: {size}, Height: {size}); Background: "{path}"; }} }}')

# Rank badges used on the record cards: (id, background, text colour, icon or None)
BADGES = [("Gold", "#f2c14e", "#2a1f05", "Icons/Crown.png"), ("Silver", "#cfd6de", "#1d242c", "Icons/Medal_Silver.png"),
          ("Bronze", "#d88a4e", "#2b1709", "Icons/Medal_Bronze.png"), ("Plain", "#2e4559", "#c9d6e2", None)]

card = '''Group {
  Anchor: (Height: 56, Bottom: 5);
  LayoutMode: Left;
  Group #Sel { Anchor: (Width: 4); Background: #ebd39b; Visible: false; }
  Button #Card {
    FlexWeight: 1;
    LayoutMode: Left;
    Padding: (Horizontal: 10);
    Style: (Default: (Background: #203141), Hovered: (Background: #2a4055), Pressed: (Background: #101b28));
    Group {
      FlexWeight: 1;
      LayoutMode: Top;
      Padding: (Vertical: 6);
      Label #CardLabel { Anchor: (Height: 18); Text: "RECORD"; Style: (FontSize: 12, TextColor: #9eafbf, RenderBold: true, VerticalAlignment: Center); }
      Label #CardValue { Anchor: (Height: 24); Text: "0"; Style: (FontSize: 18, TextColor: #e2e8ef, RenderBold: true, VerticalAlignment: Center); }
    }
    Group {
      Anchor: (Width: 74);
      LayoutMode: MiddleCenter;
'''
for bid, bg, fg, ic in BADGES:
    card += (f'      Group #Badge{bid} {{\n        Anchor: (Width: 70, Height: 26);\n        LayoutMode: Left;\n'
             f'        Background: {bg};\n        Visible: false;\n')
    if ic: card += f'        {icon(ic, 18, 24)}\n'
    card += (f'        Label #Badge{bid}Text {{ FlexWeight: 1; Text: "-"; Style: (FontSize: 14, TextColor: {fg}, RenderBold: true, '
             f'HorizontalAlignment: Center, VerticalAlignment: Center); }}\n      }}\n')
card += '    }\n  }\n}\n'
open(UI + "RecordCard.ui", "w").write(card)

# Ranking rows: (file, row bg, stripe, rank/name/value text colour, icon)
ROWS = [("LeaderboardGold.ui", "#9c7420", "#f2c14e", "#ffffff", "Icons/Medal_Gold.png"),
        ("LeaderboardSilver.ui", "#5f6a76", "#dfe6ee", "#ffffff", "Icons/Medal_Silver.png"),
        ("LeaderboardBronze.ui", "#80502d", "#e3a56b", "#ffffff", "Icons/Medal_Bronze.png"),
        ("LeaderboardSelf.ui", "#284839", "#6fcf97", "#e2f5e8", None),
        ("LeaderboardRow.ui", "#203141", "#203141", "#e2e8ef", None)]
for name, bg, stripe, fg, ic in ROWS:
    rank_col = "#a9bac8" if name == "LeaderboardRow.ui" else fg
    out = f'''Group {{
  Anchor: (Height: 42, Bottom: 4);
  LayoutMode: Left;
  Background: {bg};
  Group {{ Anchor: (Width: 4); Background: {stripe}; }}
  Group {{ Anchor: (Width: 6); }}
  {icon(ic, 24, 30, 42) if ic else 'Group { Anchor: (Width: 30); }'}
  Label #Rank {{ Anchor: (Width: 46, Height: 42); Text: "#1"; Style: (FontSize: 17, TextColor: {rank_col}, VerticalAlignment: Center, RenderBold: true); }}
  Label #Name {{ FlexWeight: 1; Text: "Player"; Style: (FontSize: 16, TextColor: {fg}, VerticalAlignment: Center, RenderBold: true); }}
  Label #Best {{ Anchor: (Width: 170, Height: 42); Text: "0"; Style: (FontSize: 18, TextColor: {fg}, HorizontalAlignment: Center, VerticalAlignment: Center, RenderBold: true); }}
  Label #Current {{ Anchor: (Width: 80, Height: 42); Text: ""; Style: (FontSize: 14, TextColor: {fg if name != "LeaderboardRow.ui" else "#b7cad9"}, HorizontalAlignment: Center, VerticalAlignment: Center); }}
}}
'''
    open(UI + name, "w").write(out)

_src = open(UI + "Leaderboard.ui").read()
head = _src.split("      Group { Anchor: (Height: 8); }\n      TabNavigation #StatTabs", 1)[0]
if head == _src:   # already the 0.3.75 layout: keep everything before the records/board area
    head = _src.split("      Group { Anchor: (Height: 8); }\n      Group {\n        FlexWeight: 1;\n        LayoutMode: Left;", 1)[0]
if "@StatBase" in head:   # first run only (0.3.75); later runs read the already-converted layout
    head = head[:head.index("@StatBase")] + head[head.index("$C.@PageOverlay"):]
own_icons = "".join(
    f'                Group #OwnIcon{n} {{ Anchor: (Width: 28, Height: 28, Left: 20, Top: 2); Background: "{p}"; Visible: false; }}\n'
    for n, p in (("Gold", "Icons/Crown.png"), ("Silver", "Icons/Medal_Silver.png"), ("Bronze", "Icons/Medal_Bronze.png")))
body = head + '''      Group { Anchor: (Height: 8); }
      Group {
        FlexWeight: 1;
        LayoutMode: Left;
        Group {
          Anchor: (Width: 280);
          LayoutMode: Top;
          Background: #152638;
          Padding: (Full: 8);
          Label { Anchor: (Height: 24); Text: "YOUR RECORDS"; Style: (FontSize: 14, TextColor: #d4ba81, RenderBold: true, VerticalAlignment: Center); }
          Group { Anchor: (Height: 4); }
          Group #RecordCards { FlexWeight: 1; LayoutMode: Top; }
          Label {
            Anchor: (Height: 36);
            Text: "Only counted while riding a pogo. Pick a record to see its leaderboard.";
            Style: (FontSize: 12, TextColor: #95a8b8, Wrap: true, VerticalAlignment: Center);
          }
        }
        Group { Anchor: (Width: 12); }
        Group {
          FlexWeight: 1;
          LayoutMode: Top;
          Group {
            Anchor: (Height: 28);
            LayoutMode: Left;
            Label #BoardTitle { FlexWeight: 1; Text: "BEST RUN"; Style: (FontSize: 20, TextColor: #ebd39b, RenderBold: true, VerticalAlignment: Center); }
            Label #BoardCount { Anchor: (Width: 220, Height: 28); Text: ""; Style: (FontSize: 13, TextColor: #95a8b8, HorizontalAlignment: End, VerticalAlignment: Center); }
          }
          Label #BoardDesc { Anchor: (Height: 20); Text: ""; Style: (FontSize: 13, TextColor: #b7cad9, VerticalAlignment: Center); }
          Group { Anchor: (Height: 6); }
          Group {
            Anchor: (Height: 58);
            LayoutMode: Left;
            Background: #22433a;
            Group { Anchor: (Width: 4); Background: #6fcf97; }
            Group {
              Anchor: (Width: 160);
              LayoutMode: Top;
              Label { Anchor: (Height: 20); Text: "YOUR RANK"; Style: (FontSize: 12, TextColor: #a8d8b9, HorizontalAlignment: Center, VerticalAlignment: Center); }
              Group {
                Anchor: (Height: 32);
                LayoutMode: Full;
                Label #OwnRank { Anchor: (Width: 160, Height: 32, Left: 0, Top: 0); Text: "-"; Style: (FontSize: 24, TextColor: #ffffff, HorizontalAlignment: Center, VerticalAlignment: Center, RenderBold: true); }
''' + own_icons + '''              }
            }
            Group { Anchor: (Width: 1); Background: #3d6b58; }
            Group {
              FlexWeight: 1;
              LayoutMode: Top;
              Label #OwnBestLabel { Anchor: (Height: 20); Text: "YOU"; Style: (FontSize: 12, TextColor: #a8d8b9, HorizontalAlignment: Center, VerticalAlignment: Center); }
              Label #OwnBest { Anchor: (Height: 32); Text: "0"; Style: (FontSize: 22, TextColor: #ffffff, HorizontalAlignment: Center, VerticalAlignment: Center, RenderBold: true); }
            }
            Group { Anchor: (Width: 1); Background: #3d6b58; }
            Group {
              FlexWeight: 1;
              LayoutMode: Top;
              Label { Anchor: (Height: 20); Text: "SERVER RECORD"; Style: (FontSize: 12, TextColor: #a8d8b9, HorizontalAlignment: Center, VerticalAlignment: Center); }
              Label #RecordText { Anchor: (Height: 32); Text: "-"; Style: (FontSize: 15, TextColor: #f2d18a, HorizontalAlignment: Center, VerticalAlignment: Center, RenderBold: true); }
            }
          }
          Group { Anchor: (Height: 8); }
          Group {
            Anchor: (Height: 28);
            Background: #101b28;
            LayoutMode: Left;
            Group { Anchor: (Width: 10); }
            Label { Anchor: (Width: 76, Height: 28); Text: "RANK"; Style: (FontSize: 12, TextColor: #95a8b8, HorizontalAlignment: Center, VerticalAlignment: Center); }
            Label { FlexWeight: 1; Text: "PLAYER"; Style: (FontSize: 12, TextColor: #95a8b8, VerticalAlignment: Center); }
            Label #ValueHeader { Anchor: (Width: 170, Height: 28); Text: "BEST RUN"; Style: (FontSize: 12, TextColor: #d4ba81, HorizontalAlignment: Center, VerticalAlignment: Center); }
            Label { Anchor: (Width: 80, Height: 28); Text: "STATUS"; Style: (FontSize: 12, TextColor: #95a8b8, HorizontalAlignment: Center, VerticalAlignment: Center); }
            Group { Anchor: (Width: 14); }
          }
          Group { Anchor: (Height: 4); }
          Group #Ranking {
            FlexWeight: 1;
            LayoutMode: TopScrolling;
            ScrollbarStyle: $C.@DefaultScrollbarStyle;
          }
          Label #Empty { Anchor: (Height: 30); Text: "Nobody on this board yet."; Style: (FontSize: 14, TextColor: #95a8b8, HorizontalAlignment: Center, VerticalAlignment: Center); }
          Group { Anchor: (Height: 1); Background: #2b3542; }
          Label #MinHint { Anchor: (Height: 24); Text: ""; Style: (FontSize: 12, TextColor: #95a8b8, HorizontalAlignment: Center, VerticalAlignment: Center); }
        }
      }
    }
  }
}
'''
open(UI + "Leaderboard.ui", "w").write(body)
print("leaderboard ui written")
