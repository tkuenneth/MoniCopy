import os
import subprocess
import sys

ARTICLES = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(ARTICLES)
DRAWING = "articles/cover_20261230.svg"
COVER = "articles/cover_20261230.png"

WIDTH, HEIGHT = 1000, 420

BRIGHT_VIOLET = "#4A1FB8"
DARK_VIOLET = "#290870"
DARKEST_VIOLET = "#231167"
VIOLET_OF_THE_SMALL_WINDOWS = "#6B47C8"
VIOLET_OF_THE_SMALL_TITLE_BARS_AND_BUTTONS = "#8262D6"
PALE_VIOLET = "#DDD2FF"
WHITE = "#FFFFFF"
AMBER, DARKER_AMBER = "#FFB95C", "#E09A3C"
CORAL = "#FF5A6E"
NEAR_BLACK = "#100502"

ROWS_OF_SMALL_WINDOWS, SMALL_WINDOWS_PER_ROW = 4, 7
FIRST_COLUMN, DISTANCE_BETWEEN_COLUMNS, SHIFT_OF_EVERY_SECOND_ROW = -70, 175, 88
FIRST_ROW, DISTANCE_BETWEEN_ROWS = -20, 122
SMALL_WINDOW_WIDTH, SMALL_WINDOW_HEIGHT, SMALL_WINDOW_CORNER = 130, 84, 8
SMALL_TITLE_BAR_HEIGHT = 18
SMALL_BUTTON_WIDTH, SMALL_BUTTON_HEIGHT, SMALL_BUTTON_CORNER = 40, 15, 5
GAP_BETWEEN_A_SMALL_BUTTON_AND_THE_WINDOW_EDGE = 12

WINDOW_LEFT, WINDOW_TOP, WINDOW_WIDTH, WINDOW_HEIGHT, WINDOW_CORNER = 190, 24, 620, 262, 18
TITLE_BAR_HEIGHT = 48

PADLOCK_CENTRE_X, PADLOCK_CENTRE_Y, RADIUS_OF_THE_CIRCLE_BEHIND_THE_PADLOCK = 264, 128, 34

LINES_OF_THE_MESSAGE_LEFT, MESSAGE_LINE_HEIGHT = 326, 16
TOPS_AND_LENGTHS_OF_THE_TWO_LINES = ((104, 420), (136, 300))

BUTTON_WIDTH, BUTTON_HEIGHT, BUTTON_CORNER, BUTTON_THICKNESS = 250, 68, 16, 7
HOLE_LEFT, HOLE_TOP, DEPTH_OF_THE_HOLE = 375, 188, 8
FALLEN_BUTTON_CENTRE_X, FALLEN_BUTTON_CENTRE_Y, RIGHT_END_OF_THE_FALLEN_BUTTON_IS_HIGHER_BY_DEGREES = 612, 330, 14


def rounded_box(left, top, width, height, corner, colour, more=""):
    return (f'<rect x="{left}" y="{top}" width="{width}" height="{height}" rx="{corner}" ry="{corner}" '
            f'fill="{colour}"{more}/>')


def soft_shadow_a_little_below_and_to_the_right_of(left, top, width, height, corner):
    return rounded_box(left + 5, top + 10, width, height, corner, NEAR_BLACK, ' opacity="0.45" filter="url(#soft)"')


def violet_ground_lighter_at_the_top_left():
    return f'<rect width="{WIDTH}" height="{HEIGHT}" fill="url(#ground)"/>'


def small_faint_window_that_still_has_its_button(left, top):
    button_left = left + SMALL_WINDOW_WIDTH - SMALL_BUTTON_WIDTH - GAP_BETWEEN_A_SMALL_BUTTON_AND_THE_WINDOW_EDGE
    button_top = top + SMALL_WINDOW_HEIGHT - SMALL_BUTTON_HEIGHT - GAP_BETWEEN_A_SMALL_BUTTON_AND_THE_WINDOW_EDGE
    return [
        '<g opacity="0.2">',
        rounded_box(left, top, SMALL_WINDOW_WIDTH, SMALL_WINDOW_HEIGHT, SMALL_WINDOW_CORNER, VIOLET_OF_THE_SMALL_WINDOWS),
        rounded_box(left, top, SMALL_WINDOW_WIDTH, SMALL_TITLE_BAR_HEIGHT, SMALL_WINDOW_CORNER,
                    VIOLET_OF_THE_SMALL_TITLE_BARS_AND_BUTTONS),
        rounded_box(button_left, button_top, SMALL_BUTTON_WIDTH, SMALL_BUTTON_HEIGHT, SMALL_BUTTON_CORNER,
                    VIOLET_OF_THE_SMALL_TITLE_BARS_AND_BUTTONS),
        "</g>",
    ]


def rows_of_small_faint_windows_all_over_the_ground():
    drawn = []
    for row in range(ROWS_OF_SMALL_WINDOWS):
        for column in range(SMALL_WINDOWS_PER_ROW):
            drawn += small_faint_window_that_still_has_its_button(
                FIRST_COLUMN + column * DISTANCE_BETWEEN_COLUMNS + row % 2 * SHIFT_OF_EVERY_SECOND_ROW,
                FIRST_ROW + row * DISTANCE_BETWEEN_ROWS,
            )
    return drawn


def dark_violet_veil_that_calms_the_small_windows():
    return f'<rect width="{WIDTH}" height="{HEIGHT}" fill="{DARK_VIOLET}" opacity="0.35"/>'


def large_white_window_with_a_coral_title_bar():
    window = WINDOW_LEFT, WINDOW_TOP, WINDOW_WIDTH, WINDOW_HEIGHT, WINDOW_CORNER
    half_a_title_bar = TITLE_BAR_HEIGHT / 2
    title_bar = rounded_box(WINDOW_LEFT, WINDOW_TOP, WINDOW_WIDTH, TITLE_BAR_HEIGHT, WINDOW_CORNER, CORAL)
    lower_half_with_square_corners = rounded_box(
        WINDOW_LEFT, WINDOW_TOP + half_a_title_bar, WINDOW_WIDTH, half_a_title_bar, 0, CORAL)
    return [
        soft_shadow_a_little_below_and_to_the_right_of(*window),
        rounded_box(*window, WHITE),
        title_bar,
        lower_half_with_square_corners,
    ]


def closed_white_padlock_on_a_coral_circle():
    x, y = PADLOCK_CENTRE_X, PADLOCK_CENTRE_Y
    coral_circle = f'<circle cx="{x}" cy="{y}" r="{RADIUS_OF_THE_CIRCLE_BEHIND_THE_PADLOCK}" fill="{CORAL}"/>'
    closed_shackle = (f'<path d="M{x - 9} {y - 2} V{y - 9} A9 9 0 0 1 {x + 9} {y - 9} V{y - 2}" '
                      f'fill="none" stroke="{WHITE}" stroke-width="5"/>')
    body = rounded_box(x - 16, y - 3, 32, 23, 5, WHITE)
    keyhole = f'<circle cx="{x}" cy="{y + 8}" r="4" fill="{CORAL}"/>'
    return [coral_circle, closed_shackle, body, keyhole]


def two_pale_bars_in_place_of_the_lines_of_a_message():
    return [rounded_box(LINES_OF_THE_MESSAGE_LEFT, top, length, MESSAGE_LINE_HEIGHT, MESSAGE_LINE_HEIGHT / 2, PALE_VIOLET)
            for top, length in TOPS_AND_LENGTHS_OF_THE_TWO_LINES]


def dark_hole_in_the_window_where_the_button_used_to_be():
    side_wall = DEPTH_OF_THE_HOLE / 2
    opening_as_large_as_the_button = rounded_box(
        HOLE_LEFT, HOLE_TOP, BUTTON_WIDTH, BUTTON_HEIGHT, BUTTON_CORNER, DARKEST_VIOLET)
    darker_bottom_of_the_hole = rounded_box(
        HOLE_LEFT + side_wall, HOLE_TOP + DEPTH_OF_THE_HOLE, BUTTON_WIDTH - 2 * side_wall, BUTTON_HEIGHT - DEPTH_OF_THE_HOLE,
        BUTTON_CORNER - side_wall, NEAR_BLACK, ' opacity="0.55"')
    return [opening_as_large_as_the_button, darker_bottom_of_the_hole]


def dark_violet_triangle_pointing_right_that_means_run():
    return (f'<path d="M-15 -20 L21 0 L-15 20 Z" fill="{DARK_VIOLET}" stroke="{DARK_VIOLET}" stroke-width="6" '
            'stroke-linejoin="round"/>')


def amber_run_button_that_fell_out_of_the_hole_and_overlaps_the_lower_edge_of_the_window():
    left, top = -BUTTON_WIDTH / 2, -BUTTON_HEIGHT / 2
    return [
        f'<g transform="translate({FALLEN_BUTTON_CENTRE_X} {FALLEN_BUTTON_CENTRE_Y}) '
        f'rotate({-RIGHT_END_OF_THE_FALLEN_BUTTON_IS_HIGHER_BY_DEGREES})">',
        soft_shadow_a_little_below_and_to_the_right_of(left, top, BUTTON_WIDTH, BUTTON_HEIGHT, BUTTON_CORNER),
        rounded_box(left, top + BUTTON_THICKNESS, BUTTON_WIDTH, BUTTON_HEIGHT, BUTTON_CORNER, DARKER_AMBER),
        rounded_box(left, top, BUTTON_WIDTH, BUTTON_HEIGHT, BUTTON_CORNER, AMBER),
        dark_violet_triangle_pointing_right_that_means_run(),
        "</g>",
    ]


def warning_window_that_blocks_a_program_and_has_lost_its_only_button():
    return [
        *large_white_window_with_a_coral_title_bar(),
        *closed_white_padlock_on_a_coral_circle(),
        *two_pale_bars_in_place_of_the_lines_of_a_message(),
        *dark_hole_in_the_window_where_the_button_used_to_be(),
        *amber_run_button_that_fell_out_of_the_hole_and_overlaps_the_lower_edge_of_the_window(),
    ]


def drawing():
    return "\n".join([
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{WIDTH}" height="{HEIGHT}" viewBox="0 0 {WIDTH} {HEIGHT}">',
        "<defs>",
        '<linearGradient id="ground" x1="0" y1="0" x2="1" y2="1">'
        f'<stop offset="0" stop-color="{BRIGHT_VIOLET}"/><stop offset="1" stop-color="{DARK_VIOLET}"/></linearGradient>',
        '<filter id="soft" x="-40%" y="-40%" width="180%" height="180%"><feGaussianBlur stdDeviation="8"/></filter>',
        "</defs>",
        violet_ground_lighter_at_the_top_left(),
        *rows_of_small_faint_windows_all_over_the_ground(),
        dark_violet_veil_that_calms_the_small_windows(),
        *warning_window_that_blocks_a_program_and_has_lost_its_only_button(),
        "</svg>",
    ]) + "\n"


def write_the_drawing(root):
    target = os.path.join(root, DRAWING)
    os.makedirs(os.path.dirname(target), exist_ok=True)
    with open(target, "w", encoding="utf-8", newline="\n") as file:
        file.write(drawing())
    print("writing " + DRAWING)


def write_the_cover_from_the_drawing(root):
    subprocess.run(["magick", os.path.join(root, DRAWING), "-strip", "-alpha", "off",
                    "-define", "png:exclude-chunks=date,time", "PNG24:" + os.path.join(root, COVER)], check=True)
    print("writing " + COVER)


options = [argument for argument in sys.argv[1:] if argument.startswith("--")]
folders = [argument for argument in sys.argv[1:] if not argument.startswith("--")]
root = folders[0] if folders else ROOT
write_the_drawing(root)
if "--drawing-only" not in options:
    write_the_cover_from_the_drawing(root)
