import os
import subprocess
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

FINDER_WINDOW_WIDTH, FINDER_WINDOW_HEIGHT = 800, 400
APP_ICON_PLACED_BY_CREATE_DMG_CENTRE_FROM_TOP_LEFT = (200, 140)
APPLICATIONS_FOLDER_PLACED_BY_CREATE_DMG_CENTRE_FROM_TOP_LEFT = (600, 135)

PIXELS_PER_POINT_FOR_RETINA_SCREENS = 2
DOTS_PER_INCH_THAT_MAKE_FINDER_SHOW_IT_AT_WINDOW_SIZE = 72 * PIXELS_PER_POINT_FOR_RETINA_SCREENS

ALL_THREE_CHEVRONS_WIDTH, ALL_THREE_CHEVRONS_HEIGHT = 93, 78
STROKE = 11
STEP_FROM_ONE_CHEVRON_TO_THE_NEXT = 27

DARK_VIOLET = "#290870"
FAINT_NEAR_THE_APP, STRONGER_HALFWAY, FULL_NEAR_THE_FOLDER = 0.25, 0.55, 1

HALFWAY_BETWEEN_THE_ICONS_FROM_THE_LEFT = (
    APP_ICON_PLACED_BY_CREATE_DMG_CENTRE_FROM_TOP_LEFT[0] + APPLICATIONS_FOLDER_PLACED_BY_CREATE_DMG_CENTRE_FROM_TOP_LEFT[0]
) / 2
HALFWAY_BETWEEN_THE_ICONS_FROM_THE_TOP = (
    APP_ICON_PLACED_BY_CREATE_DMG_CENTRE_FROM_TOP_LEFT[1] + APPLICATIONS_FOLDER_PLACED_BY_CREATE_DMG_CENTRE_FROM_TOP_LEFT[1]
) / 2


def chevron_pointing_right(steps_towards_the_folder, strength):
    left = HALFWAY_BETWEEN_THE_ICONS_FROM_THE_LEFT - ALL_THREE_CHEVRONS_WIDTH / 2 + STROKE / 2
    depth = ALL_THREE_CHEVRONS_WIDTH - STROKE - 2 * STEP_FROM_ONE_CHEVRON_TO_THE_NEXT
    half_height = (ALL_THREE_CHEVRONS_HEIGHT - STROKE) / 2
    back = left + steps_towards_the_folder * STEP_FROM_ONE_CHEVRON_TO_THE_NEXT
    upper_end = f"M {back},{HALFWAY_BETWEEN_THE_ICONS_FROM_THE_TOP - half_height}"
    down_to_the_tip = f"L {back + depth},{HALFWAY_BETWEEN_THE_ICONS_FROM_THE_TOP}"
    back_to_the_lower_end = f"L {back},{HALFWAY_BETWEEN_THE_ICONS_FROM_THE_TOP + half_height}"
    return (
        f'<path d="{upper_end} {down_to_the_tip} {back_to_the_lower_end}" fill="none"'
        f' stroke="{DARK_VIOLET}" stroke-opacity="{strength}" stroke-width="{STROKE}"'
        ' stroke-linecap="round" stroke-linejoin="round"/>'
    )


THREE_CHEVRONS_GETTING_STRONGER_FROM_THE_APP_TO_THE_APPLICATIONS_FOLDER = [
    chevron_pointing_right(0, FAINT_NEAR_THE_APP),
    chevron_pointing_right(1, STRONGER_HALFWAY),
    chevron_pointing_right(2, FULL_NEAR_THE_FOLDER),
]

TRANSPARENT_INSTALLER_WINDOW_BACKGROUND_SAYING_DRAG_THE_APP_INTO_THE_APPLICATIONS_FOLDER = "\n".join([
    f'<svg xmlns="http://www.w3.org/2000/svg" width="{FINDER_WINDOW_WIDTH}" height="{FINDER_WINDOW_HEIGHT}"'
    f' viewBox="0 0 {FINDER_WINDOW_WIDTH} {FINDER_WINDOW_HEIGHT}">',
    *THREE_CHEVRONS_GETTING_STRONGER_FROM_THE_APP_TO_THE_APPLICATIONS_FOLDER,
    "</svg>",
])


def write(root, name, svg):
    target = os.path.join(root, name)
    os.makedirs(os.path.dirname(target), exist_ok=True)
    with tempfile.TemporaryDirectory() as folder:
        drawing = os.path.join(folder, "drawing.svg")
        rendered = os.path.join(folder, "rendered.png")
        with open(drawing, "w", encoding="utf-8", newline="") as file:
            file.write(svg)
        subprocess.run([
            "rsvg-convert", "--zoom", str(PIXELS_PER_POINT_FOR_RETINA_SCREENS), "--output", rendered, drawing,
        ], check=True)
        subprocess.run([
            "magick", rendered,
            "-units", "PixelsPerInch", "-density", str(DOTS_PER_INCH_THAT_MAKE_FINDER_SHOW_IT_AT_WINDOW_SIZE),
            "-define", "png:exclude-chunks=date,time", "PNG32:" + target,
        ], check=True)
    print("wrote " + name.replace(os.sep, "/"))


write(
    sys.argv[1] if len(sys.argv) > 1 else ROOT,
    os.path.join("artwork", "dmg-background.png"),
    TRANSPARENT_INSTALLER_WINDOW_BACKGROUND_SAYING_DRAG_THE_APP_INTO_THE_APPLICATIONS_FOLDER,
)
