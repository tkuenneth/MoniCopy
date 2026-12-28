import math
import os
import random
import subprocess
import sys
import tempfile

ARTWORK = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(ARTWORK)
FONTS = os.path.join(ARTWORK, "fonts")
PREVIEW = "artwork/GitHub social media preview.png"

WIDTH, HEIGHT = 1280, 640
CENTRE = WIDTH / 2

BRIGHT_VIOLET = "#4A1FB8"
DARK_VIOLET = "#290870"
VIOLET_OF_THE_BACK_PANELS_ON_THE_GROUND = "#5B38B4"
VIOLET_OF_THE_FRONT_PANELS_ON_THE_GROUND = "#5230A8"
PALE_VIOLET = "#DDD2FF"
LAVENDER = "#E9DDFF"
WHITE = "#FFFFFF"
AMBER, DARKER_AMBER = "#FFB95C", "#E09A3C"
CORAL, DARKER_CORAL = "#FF5A6E", "#D8485B"
NEAR_BLACK = "#100502"

SENTENCE = "An easy-to-use folder copy app"
SENTENCE_SIZE, SENTENCE_BASELINE = 42, 104

NAME_WITH_ONE_LETTER_PER_SHEET = "MoniCopy"
SHEET_WIDTH, SHEET_HEIGHT, SHEET_CORNER = 118, 158, 7
LETTER_SIZE, LETTER_BASELINE_BELOW_THE_MIDDLE_OF_ITS_SHEET = 128, 45
MIDDLE_OF_THE_FIRST_SHEET, DISTANCE_BETWEEN_SHEETS = 186, 129.7
FLIGHT_STARTS_AND_ENDS_AT_THIS_DISTANCE_FROM_THE_TOP, RISE_OF_THE_FLIGHT = 362, 128
DEGREES_EACH_SHEET_LEANS_FIRST_LEFT_THEN_RIGHT = (-14, -9, -5, -2, 2, 5, 9, 14)

FOLDER_WIDTH, FOLDER_HEIGHT, FOLDER_TOP_WITHOUT_ITS_TAB = 300, 180, 398
SOURCE_FOLDER_LEFT, DESTINATION_FOLDER_LEFT = 86, 894

SIGNATURE = "tkuenneth.dev"
SIGNATURE_SIZE, SIGNATURE_BASELINE = 34, 556

ROWS_ON_THE_GROUND, FOLDERS_PER_ROW = 5, 8
FIRST_COLUMN, DISTANCE_BETWEEN_COLUMNS, SHIFT_OF_EVERY_SECOND_ROW = -60, 180, 90
FIRST_ROW, DISTANCE_BETWEEN_ROWS = 20, 140
SMALL_FOLDER_WIDTH, SMALL_FOLDER_HEIGHT = 118, 84
SMALL_FOLDERS_LIE_CROOKED_BY_UP_TO_DEGREES = 6
SEED_THAT_ALWAYS_TILTS_THE_SMALL_FOLDERS_THE_SAME_WAY = 3


def text(x, baseline, size, content, colour, weight):
    return (f'<text x="{x}" y="{baseline}" font-family="Barlow" font-weight="{weight}" font-size="{size}" '
            f'text-anchor="middle" fill="{colour}">{content}</text>')


def back_panel_of_a_folder_with_its_tab_at_the_upper_left(left, top, width, height, colour):
    right, bottom = left + width, top + height
    corner = width * 0.035
    top_of_the_tab, end_of_the_tab = top - height * 0.14, left + width * 0.34
    where_the_slope_of_the_tab_meets_the_panel = end_of_the_tab + corner + height * 0.14
    return (
        f'<path fill="{colour}" d="M{left} {bottom - corner} V{top_of_the_tab + corner} '
        f'Q{left} {top_of_the_tab} {left + corner} {top_of_the_tab} H{end_of_the_tab - corner} '
        f'Q{end_of_the_tab} {top_of_the_tab} {end_of_the_tab + corner} {top_of_the_tab + corner} '
        f'L{where_the_slope_of_the_tab_meets_the_panel} {top} H{right - corner} Q{right} {top} {right} {top + corner} '
        f'V{bottom - corner} Q{right} {bottom} {right - corner} {bottom} H{left + corner} '
        f'Q{left} {bottom} {left} {bottom - corner} Z"/>'
    )


def front_panel_of_a_folder_whose_upper_edge_is_a_little_lower_than_the_back(left, top, width, height, colour):
    return (f'<rect x="{left}" y="{top + height * 0.16}" width="{width}" height="{height * 0.84}" '
            f'rx="{width * 0.035}" fill="{colour}"/>')


def violet_ground_lighter_at_the_top_left():
    return f'<rect width="{WIDTH}" height="{HEIGHT}" fill="url(#ground)"/>'


def rows_of_small_faint_folders_all_over_the_ground():
    chance = random.Random(SEED_THAT_ALWAYS_TILTS_THE_SMALL_FOLDERS_THE_SAME_WAY)
    drawn = []
    for row in range(ROWS_ON_THE_GROUND):
        top = FIRST_ROW + row * DISTANCE_BETWEEN_ROWS
        for column in range(FOLDERS_PER_ROW):
            left = FIRST_COLUMN + column * DISTANCE_BETWEEN_COLUMNS + row % 2 * SHIFT_OF_EVERY_SECOND_ROW
            degrees = chance.uniform(-SMALL_FOLDERS_LIE_CROOKED_BY_UP_TO_DEGREES, SMALL_FOLDERS_LIE_CROOKED_BY_UP_TO_DEGREES)
            place_and_size = left, top, SMALL_FOLDER_WIDTH, SMALL_FOLDER_HEIGHT
            drawn += [
                f'<g transform="rotate({degrees:.1f} {left + SMALL_FOLDER_WIDTH / 2} {top + SMALL_FOLDER_HEIGHT / 2})" opacity="0.38">',
                back_panel_of_a_folder_with_its_tab_at_the_upper_left(*place_and_size, VIOLET_OF_THE_BACK_PANELS_ON_THE_GROUND),
                front_panel_of_a_folder_whose_upper_edge_is_a_little_lower_than_the_back(*place_and_size, VIOLET_OF_THE_FRONT_PANELS_ON_THE_GROUND),
                "</g>",
            ]
    return drawn


def dark_violet_veil_that_calms_the_small_folders():
    return f'<rect width="{WIDTH}" height="{HEIGHT}" fill="{DARK_VIOLET}" opacity="0.35"/>'


def one_sentence_at_the_top():
    return text(CENTRE, SENTENCE_BASELINE, SENTENCE_SIZE, SENTENCE, PALE_VIOLET, 500)


def white_sheet_with_a_soft_shadow_and_one_dark_violet_letter(letter, middle_x, middle_y, degrees):
    left, top = -SHEET_WIDTH / 2, -SHEET_HEIGHT / 2
    return [
        f'<g transform="translate({middle_x:.1f} {middle_y:.1f}) rotate({degrees})">',
        f'<rect x="{left + 4}" y="{top + 7}" width="{SHEET_WIDTH}" height="{SHEET_HEIGHT}" rx="{SHEET_CORNER}" '
        f'fill="{NEAR_BLACK}" opacity="0.4" filter="url(#soft)"/>',
        f'<rect x="{left}" y="{top}" width="{SHEET_WIDTH}" height="{SHEET_HEIGHT}" rx="{SHEET_CORNER}" fill="{WHITE}"/>',
        text(0, LETTER_BASELINE_BELOW_THE_MIDDLE_OF_ITS_SHEET, LETTER_SIZE, letter, DARK_VIOLET, 700),
        "</g>",
    ]


def eight_sheets_that_spell_the_name_and_fly_in_an_arc_from_the_left_folder_to_the_right_one():
    last = len(NAME_WITH_ONE_LETTER_PER_SHEET) - 1
    drawn = []
    for number, letter in enumerate(NAME_WITH_ONE_LETTER_PER_SHEET):
        drawn += white_sheet_with_a_soft_shadow_and_one_dark_violet_letter(
            letter,
            MIDDLE_OF_THE_FIRST_SHEET + number * DISTANCE_BETWEEN_SHEETS,
            FLIGHT_STARTS_AND_ENDS_AT_THIS_DISTANCE_FROM_THE_TOP - RISE_OF_THE_FLIGHT * math.sin(math.pi * number / last),
            DEGREES_EACH_SHEET_LEANS_FIRST_LEFT_THEN_RIGHT[number],
        )
    return drawn


def app_name_being_copied_from_the_amber_source_folder_to_the_coral_destination_folder():
    source = SOURCE_FOLDER_LEFT, FOLDER_TOP_WITHOUT_ITS_TAB, FOLDER_WIDTH, FOLDER_HEIGHT
    destination = DESTINATION_FOLDER_LEFT, FOLDER_TOP_WITHOUT_ITS_TAB, FOLDER_WIDTH, FOLDER_HEIGHT
    return [
        back_panel_of_a_folder_with_its_tab_at_the_upper_left(*source, DARKER_AMBER),
        back_panel_of_a_folder_with_its_tab_at_the_upper_left(*destination, DARKER_CORAL),
        *eight_sheets_that_spell_the_name_and_fly_in_an_arc_from_the_left_folder_to_the_right_one(),
        front_panel_of_a_folder_whose_upper_edge_is_a_little_lower_than_the_back(*source, AMBER),
        front_panel_of_a_folder_whose_upper_edge_is_a_little_lower_than_the_back(*destination, CORAL),
    ]


def signature_between_the_two_folders():
    return text(CENTRE, SIGNATURE_BASELINE, SIGNATURE_SIZE, SIGNATURE, LAVENDER, 700)


def drawing():
    return "\n".join([
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{WIDTH}" height="{HEIGHT}" viewBox="0 0 {WIDTH} {HEIGHT}">',
        "<defs>",
        '<linearGradient id="ground" x1="0" y1="0" x2="1" y2="1">'
        f'<stop offset="0" stop-color="{BRIGHT_VIOLET}"/><stop offset="1" stop-color="{DARK_VIOLET}"/></linearGradient>',
        '<filter id="soft" x="-40%" y="-40%" width="180%" height="180%"><feGaussianBlur stdDeviation="8"/></filter>',
        "</defs>",
        violet_ground_lighter_at_the_top_left(),
        *rows_of_small_faint_folders_all_over_the_ground(),
        dark_violet_veil_that_calms_the_small_folders(),
        one_sentence_at_the_top(),
        *app_name_being_copied_from_the_amber_source_folder_to_the_coral_destination_folder(),
        signature_between_the_two_folders(),
        "</svg>",
    ]) + "\n"


def environment_that_knows_only_the_fonts_in_this_folder(workshop):
    configuration = os.path.join(workshop, "fonts.conf")
    with open(configuration, "w", encoding="utf-8") as target:
        target.write('<?xml version="1.0"?><!DOCTYPE fontconfig SYSTEM "fonts.dtd"><fontconfig>'
                     f'<dir>{FONTS}</dir><cachedir>{os.path.join(workshop, "cache")}</cachedir></fontconfig>')
    return dict(os.environ, FONTCONFIG_FILE=configuration, PANGOCAIRO_BACKEND="fc")


def write_the_preview(root):
    preview = os.path.join(root, PREVIEW)
    os.makedirs(os.path.dirname(preview), exist_ok=True)
    with tempfile.TemporaryDirectory() as workshop:
        source, picture = os.path.join(workshop, "preview.svg"), os.path.join(workshop, "preview.png")
        with open(source, "w", encoding="utf-8", newline="\n") as target:
            target.write(drawing())
        subprocess.run(["rsvg-convert", "-w", str(WIDTH), "-h", str(HEIGHT), "-o", picture, source],
                       check=True, env=environment_that_knows_only_the_fonts_in_this_folder(workshop))
        subprocess.run(["magick", picture, "-strip", "-alpha", "off", "PNG24:" + preview], check=True)
    print("writing " + PREVIEW)


write_the_preview(sys.argv[1] if len(sys.argv) > 1 else ROOT)
