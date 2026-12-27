import os
import shutil
import struct
import subprocess
import sys
import tempfile
import zlib

ARTWORK = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(ARTWORK)
INKSCAPE = shutil.which("inkscape") or "/Applications/Inkscape.app/Contents/MacOS/inkscape"

LIGHT_GREY = "#e6e6e6"
DARK_GREY = "#333333"


def path(steps):
    return " ".join(line for _, line in steps)


OPEN_FOLDER_LEANING_TO_THE_RIGHT_MADE_OF_A_FRONT_PANEL_AND_A_BACK_PANEL_WITH_A_TAB = [
    ("the front panel's upper edge, falling from the upper left to the right",
     "m -1801.0063,703.1272 1015.3136,374.6543"),
    ("the front panel's upper right corner, rounded",
     "c 20.08313,7.4108 26.45755,28.4155 14.10572,46.6754"),
    ("the front panel's right edge, down to the lower right corner",
     "l -323.69372,482.1468"),
    ("the front panel's lower edge, back to the lower left corner",
     "-1088.3142,-401.5918"),
    ("the front panel's left edge, up again",
     "323.6938,-482.14681"),
    ("the front panel's upper left corner, rounded",
     "c 12.1924,-18.31867 38.6523,-27.20745 58.7354,-19.79671 z"),
    ("the back panel behind it: its short upper edge on the left, as far as the tab",
     "m -102.6512,-144.36135 102.1689,37.70069"),
    ("the tab's left edge, upwards",
     "23.0556,-62.48084"),
    ("the tab's left corner, rounded",
     "c 5.5287,-14.98265 22.3305,-22.72689 37.3131,-17.19824"),
    ("the tab's upper edge",
     "l 255.8208,94.39877"),
    ("the tab's right corner, rounded",
     "c 14.9827,5.52865 22.7269,22.33046 17.1983,37.31311"),
    ("the tab's right edge, downwards",
     "l -23.0557,62.48084"),
    ("the back panel's long upper edge, from the tab to the right",
     "602.65318,222.38114"),
    ("the back panel's upper right corner, rounded",
     "c 20.08313,7.41075 30.4423,29.8859 23.03155,49.96902"),
    ("the back panel's right edge, a short way down to the front panel",
     "l -21.11474,57.22096"),
    ("back to the left along the front panel's upper edge",
     "-914.57919,-337.48292"),
    ("around the front panel's upper left corner",
     "c -20.0831,-7.41074 -46.543,1.47804 -58.7354,19.79671"),
    ("down along the front panel's left edge to the lower left corner",
     "l -323.6938,482.14681"),
    ("the back panel's left edge, up again",
     "229.9684,-623.2145"),
    ("the back panel's upper left corner, rounded",
     "c 7.4107,-20.08312 29.8859,-30.44229 49.969,-23.03155 z"),
]

DARK_OUTLINE_OF_THE_FOLDER_ITS_OUTER_EDGE_WITH_AN_OPENING_FOR_EACH_PANEL = [
    ("the back panel's opening: along the front panel's upper edge, to the right",
     "m -1791.6854,705.36049 902.46488,333.00871"),
    ("a short way up the right side",
     "16.64477,-45.10701"),
    ("the upper right corner, first half",
     "c 2.47025,-6.69391 1.99561,-13.75022 -0.82048,-19.85966"),
    ("the upper right corner, second half",
     "-2.81608,-6.10937 -7.87304,-11.05367 -14.56741,-13.52385"),
    ("the long upper edge, back to the tab",
     "l -614.76616,-226.84909"),
    ("up the tab's right side",
     "27.5256,-74.59448"),
    ("the tab's right corner, first half",
     "c 1.5292,-4.14413 1.1875,-8.61646 -0.5223,-12.32595"),
    ("the tab's right corner, second half",
     "-1.7097,-3.70949 -4.8881,-6.87435 -9.0323,-8.40355"),
    ("the tab's upper edge, to the left",
     "l -255.8207,-94.39877"),
    ("the tab's left corner, first half",
     "c -4.1442,-1.5292 -8.6165,-1.18748 -12.326,0.52229"),
    ("the tab's left corner, second half",
     "-3.7095,1.70976 -6.8743,4.88815 -8.4035,9.03229"),
    ("down the tab's left side",
     "l -27.5257,74.59447"),
    ("the short upper edge on the left",
     "-114.2825,-42.17066"),
    ("the upper left corner, first half",
     "c -6.6944,-2.47025 -13.751,-1.99561 -19.8608,0.82048"),
    ("the upper left corner, second half",
     "-6.1097,2.81608 -11.0544,7.87304 -13.5246,14.56741"),
    ("down the left side",
     "l -192.5029,521.67888"),
    ("up along the front panel's left edge",
     "263.3785,-392.30253"),
    ("around the front panel's upper left corner, first half",
     "c 7.7336,-11.6337 19.879,-20.00961 33.1383,-24.5337"),
    ("around the front panel's upper left corner, second half",
     "13.2594,-4.52408 28.0521,-4.86051 40.8033,-0.15528 z"),
    ("the outer edge of the whole folder: where the back panel ends, on along the front panel's upper edge",
     "m 926.69215,341.94861 88.62078,32.7014"),
    ("the front panel's upper right corner, first part",
     "c 3.66597,1.3528 6.9961,3.1249 10.2086,5.2158"),
    ("the front panel's upper right corner, second part",
     "8.26181,5.5839 13.92986,13.2893 16.66066,22.084"),
    ("the front panel's upper right corner, third part",
     "2.73081,8.7947 2.48261,18.301 -0.9875,27.705"),
    ("the front panel's upper right corner, last part",
     "-1.29394,3.5066 -3.18368,7.1555 -5.61041,10.7873"),
    ("the front panel's right edge, downwards",
     "l -323.69308,482.1469"),
    ("the last bit of the right edge, to the sharp lower right corner",
     "-5.6427,8.4212"),
    ("the lower edge, back to the lower left corner",
     "-1109.9912,-409.5907"),
    ("the back panel's left edge, upwards",
     "234.4383,-635.32384"),
    ("the back panel's upper left corner, first half",
     "c 4.9405,-13.38876 14.8297,-23.50266 26.9904,-28.97544"),
    ("the back panel's upper left corner, second half",
     "12.0013,-5.5316 26.1734,-6.64027 39.5622,-1.69978"),
    ("the short upper edge, as far as the tab",
     "l 90.0552,33.23072"),
    ("the tab's left edge, upwards",
     "18.5857,-50.36721"),
    ("the tab's left corner, first half",
     "c 3.9995,-10.83851 12.1089,-19.07385 21.9282,-23.5997"),
    ("the tab's left corner, second half",
     "9.8192,-4.52586 21.3482,-5.34222 32.1867,-1.34277"),
    ("the tab's upper edge",
     "l 255.8208,94.39877"),
    ("the tab's right corner, first half",
     "c 10.8386,3.99945 19.0739,12.10892 23.5997,21.92816"),
    ("the tab's right corner, second half",
     "4.5259,9.81924 5.3423,21.34825 1.3428,32.18676"),
    ("the tab's right edge, downwards",
     "l -18.5857,50.36721"),
    ("the back panel's long upper edge, to the right",
     "590.53892,217.91058"),
    ("the back panel's upper right corner, first half",
     "c 13.38875,4.94023 23.50266,14.82886 28.97544,26.98887"),
    ("the back panel's upper right corner, second half",
     "5.53159,12.00064 6.64027,26.17193 1.69977,39.56007"),
    ("the back panel's right edge, a short way down to the front panel",
     "l -16.64476,45.1073 z"),
    ("the front panel's opening: its upper edge, from right to left",
     "m 79.68084,56.9287 -1015.31299,-374.65004"),
    ("the upper left corner, first half",
     "c -7.1725,-2.6467 -15.7814,-2.38261 -23.6614,0.32349"),
    ("the upper left corner, second half",
     "-8.0395,2.64728 -15.3503,7.73659 -19.8091,14.42155"),
    ("the left edge, downwards",
     "l -314.4991,468.5126"),
    ("the lower edge, to the right",
     "1063.29,392.3578"),
    ("the right edge, upwards",
     "317.9915,-473.5663"),
    ("the upper right corner, first part",
     "c 1.18395,-1.7362 2.04913,-3.5901 2.75491,-5.5027"),
    ("the upper right corner, second part",
     "1.47039,-3.9848 1.58978,-7.7437 0.61815,-10.9997"),
    ("the upper right corner, third part",
     "-0.97163,-3.256 -3.13487,-6.2274 -6.50676,-8.3771"),
    ("the upper right corner, last part",
     "-1.31687,-0.8481 -3.01135,-1.6545 -4.92403,-2.3602 z"),
]

INKSCAPE_PAGE_WITH_ARROWS_AND_COLOURS_THAT_ARE_NOT_USED = '''<?xml version="1.0" encoding="UTF-8" standalone="no"?>
<!-- Created with Inkscape (http://www.inkscape.org/) -->

<svg
   xmlns:dc="http://purl.org/dc/elements/1.1/"
   xmlns:cc="http://creativecommons.org/ns#"
   xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#"
   xmlns:svg="http://www.w3.org/2000/svg"
   xmlns="http://www.w3.org/2000/svg"
   xmlns:sodipodi="http://sodipodi.sourceforge.net/DTD/sodipodi-0.dtd"
   xmlns:inkscape="http://www.inkscape.org/namespaces/inkscape"
   width="1869.1461mm"
   height="1301.2307mm"
   viewBox="0 0 1869.1461 1301.2307"
   version="1.1"
   id="svg8"
   sodipodi:docname="MoniCopy.svg"
   inkscape:version="0.92.2 (5c3e80d, 2017-08-06)">
  <defs
     id="defs2">
    <marker
       inkscape:stockid="Arrow1Lstart"
       orient="auto"
       refY="0"
       refX="0"
       id="Arrow1Lstart"
       style="overflow:visible"
       inkscape:isstock="true">
      <path
         id="path4575"
         d="M 0,0 5,-5 -12.5,0 5,5 Z"
         style="fill:#000000;fill-opacity:1;fill-rule:evenodd;stroke:#000000;stroke-width:1.00000003pt;stroke-opacity:1"
         transform="matrix(0.8,0,0,0.8,10,0)"
         inkscape:connector-curvature="0" />
    </marker>
    <marker
       inkscape:stockid="Arrow2Lstart"
       orient="auto"
       refY="0"
       refX="0"
       id="Arrow2Lstart"
       style="overflow:visible"
       inkscape:isstock="true">
      <path
         id="path4593"
         style="fill:#000000;fill-opacity:1;fill-rule:evenodd;stroke:#000000;stroke-width:0.625;stroke-linejoin:round;stroke-opacity:1"
         d="M 8.7185878,4.0337352 -2.2072895,0.01601326 8.7185884,-4.0017078 c -1.7454984,2.3720609 -1.7354408,5.6174519 -6e-7,8.035443 z"
         transform="matrix(1.1,0,0,1.1,1.1,0)"
         inkscape:connector-curvature="0" />
    </marker>
    <style
       id="style3699"
       type="text/css">
    .fil0 {fill:#D7CC75}
    .fil1 {fill:#373435;fill-rule:nonzero}
  </style>
  </defs>
  <sodipodi:namedview
     id="base"
     pagecolor="#ffffff"
     bordercolor="#666666"
     borderopacity="1.0"
     inkscape:pageopacity="0.0"
     inkscape:pageshadow="2"
     inkscape:zoom="0.0875"
     inkscape:cx="5557.6201"
     inkscape:cy="2881.1976"
     inkscape:document-units="mm"
     inkscape:current-layer="layer1"
     showgrid="false"
     inkscape:window-width="1920"
     inkscape:window-height="1001"
     inkscape:window-x="-9"
     inkscape:window-y="-9"
     inkscape:window-maximized="1"
     fit-margin-top="0"
     fit-margin-left="0"
     fit-margin-right="0"
     fit-margin-bottom="0" />
  <metadata
     id="metadata5">
    <rdf:RDF>
      <cc:Work
         rdf:about="">
        <dc:format>image/svg+xml</dc:format>
        <dc:type
           rdf:resource="http://purl.org/dc/dcmitype/StillImage" />
        <dc:title></dc:title>
      </cc:Work>
    </rdf:RDF>
  </metadata>
  <g
     inkscape:label="Ebene 1"
     inkscape:groupmode="layer"
     id="layer1"
     transform="translate(2589.5803,-127.95388)">
'''

LEFTOVER_POINT_THAT_NOBODY_SEES = '''    <path
       style="fill:none;stroke:#000000;stroke-width:0.26458332px;stroke-linecap:butt;stroke-linejoin:miter;stroke-opacity:1"
       d="M 931.33332,-162.61905 Z"
       id="path3766"
       inkscape:connector-curvature="0" />
'''

BOTH_FOLDERS_START = '''    <g
       id="g4947">
'''


def light_grey_folder_with_a_dark_outline(shift, group, filling, outline):
    return f'''      <g
         transform="translate({shift})"
         id="{group}">
        <path
           class="fil0"
           d="{path(OPEN_FOLDER_LEANING_TO_THE_RIGHT_MADE_OF_A_FRONT_PANEL_AND_A_BACK_PANEL_WITH_A_TAB)}"
           id="{filling}"
           inkscape:connector-curvature="0"
           style="clip-rule:evenodd;fill:{LIGHT_GREY};fill-rule:evenodd;stroke-width:0.16989525;image-rendering:optimizeQuality;shape-rendering:geometricPrecision;text-rendering:geometricPrecision" />
        <path
           class="fil1"
           d="{path(DARK_OUTLINE_OF_THE_FOLDER_ITS_OUTER_EDGE_WITH_AN_OPENING_FOR_EACH_PANEL)}"
           id="{outline}"
           inkscape:connector-curvature="0"
           style="clip-rule:evenodd;fill:{DARK_GREY};fill-rule:nonzero;stroke-width:0.16989525;image-rendering:optimizeQuality;shape-rendering:geometricPrecision;text-rendering:geometricPrecision" />
      </g>
'''


FOLDER_BEHIND_AT_THE_UPPER_RIGHT = light_grey_folder_with_a_dark_outline(
    shift="27.214285,-387.04762", group="g4918", filling="folder", outline="outline",
)

THE_SAME_FOLDER_AGAIN_IN_FRONT_AT_THE_LOWER_LEFT = light_grey_folder_with_a_dark_outline(
    shift="-394.15218,-207.1861", group="g4918-9", filling="folder-9", outline="outline-0",
)

BOTH_FOLDERS_END = '''    </g>
'''

PAGE_ENDS = '''  </g>
</svg>
'''

A_FOLDER_AND_ITS_COPY = "".join([
    INKSCAPE_PAGE_WITH_ARROWS_AND_COLOURS_THAT_ARE_NOT_USED,
    LEFTOVER_POINT_THAT_NOBODY_SEES,
    BOTH_FOLDERS_START,
    FOLDER_BEHIND_AT_THE_UPPER_RIGHT,
    THE_SAME_FOLDER_AGAIN_IN_FRONT_AT_THE_LOWER_LEFT,
    BOTH_FOLDERS_END,
    PAGE_ENDS,
])


ICON_SIZE = 1024
THE_WHOLE_PAGE = "--export-area=0:0:7064.4891968503935:4918.037491338584"
BYTES_PER_PIXEL = 4
PIXELS_PER_METRE = 4724
MAC_ICON_SIZES = (16, 32, 128, 256, 512)
WINDOWS_ICON_SIZE = 256
ABOUT_PICTURE_SIZE = 96


def run(*command):
    subprocess.run(command, check=True, stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL)


def chunk(name, content):
    return struct.pack(">I", len(content)) + name + content + struct.pack(">I", zlib.crc32(name + content))


def paeth_filter(left, above, above_left):
    to_left, to_above, to_above_left = abs(above - above_left), abs(left - above_left), abs(left + above - 2 * above_left)
    if to_left <= to_above and to_left <= to_above_left:
        return left
    return above if to_above <= to_above_left else above_left


PNG_ROW_FILTERS = (
    lambda left, above, above_left: 0,
    lambda left, above, above_left: left,
    lambda left, above, above_left: above,
    lambda left, above, above_left: (left + above) // 2,
    paeth_filter,
)


def row_with_the_best_png_filter(row, above):
    if not any(row) and not any(above):
        return bytes(len(row) + 1)
    margin = bytes(BYTES_PER_PIXEL)
    neighbours = list(zip(row, margin + row, above, margin + above))
    candidates = [
        bytes([number]) + bytes([(value - prediction(*around)) & 255 for value, *around in neighbours])
        for number, prediction in enumerate(PNG_ROW_FILTERS)
    ]
    return min(candidates, key=lambda candidate: sum(min(value, 256 - value) for value in candidate[1:]))


def png_of(rows):
    above, packed_rows = bytes(len(rows[0])), []
    for row in rows:
        packed_rows.append(row_with_the_best_png_filter(row, above))
        above = row
    packer = zlib.compressobj(9, zlib.DEFLATED, 15, 8, zlib.Z_FILTERED)
    packed = packer.compress(b"".join(packed_rows)) + packer.flush()
    return b"".join([
        b"\x89PNG\r\n\x1a\n",
        chunk(b"IHDR", struct.pack(">IIBBBBB", len(rows[0]) // BYTES_PER_PIXEL, len(rows), 8, 6, 0, 0, 0)),
        chunk(b"sBIT", bytes([8, 8, 8, 8])),
        chunk(b"pHYs", struct.pack(">IIB", PIXELS_PER_METRE, PIXELS_PER_METRE, 1)),
        *(chunk(b"IDAT", packed[start:start + 8192]) for start in range(0, len(packed), 8192)),
        chunk(b"IEND", b""),
    ])


def png_made_by_imagemagick(source, size, workshop, *steps):
    pixels_file = os.path.join(workshop, "pixels.rgba")
    run("magick", source, *steps, "-depth", "8", "RGBA:" + pixels_file)
    with open(pixels_file, "rb") as file:
        pixels = file.read()
    row = size * BYTES_PER_PIXEL
    return png_of([pixels[start:start + row] for start in range(0, len(pixels), row)])


def square_picture_of(drawing, workshop):
    drawn = os.path.join(workshop, "drawing.png")
    run(INKSCAPE, drawing, THE_WHOLE_PAGE, "-w", str(ICON_SIZE), "-o", drawn)
    square = f"{ICON_SIZE}x{ICON_SIZE}"
    return png_made_by_imagemagick(drawn, ICON_SIZE, workshop, "-background", "none", "-gravity", "center", "-extent", square)


def smaller_picture_of(picture, size, scaling, workshop):
    return png_made_by_imagemagick(picture, size, workshop, "-filter", scaling, "-resize", f"{size}x{size}")


def windows_icon_of(picture, workshop):
    png = smaller_picture_of(picture, WINDOWS_ICON_SIZE, "Spline", workshop)
    one_icon = struct.pack("<HHH", 0, 1, 1)
    size_256_is_written_as_0 = WINDOWS_ICON_SIZE % 256
    where_it_is = struct.pack("<BBBBHHII", size_256_is_written_as_0, size_256_is_written_as_0, 0, 0, 1, 32, len(png), 22)
    return one_icon + where_it_is + png


def mac_icon_of(picture, target, workshop):
    iconset = os.path.join(workshop, "MoniCopy.iconset")
    os.makedirs(iconset)
    for size in MAC_ICON_SIZES:
        for name, pixels in ((f"icon_{size}x{size}.png", size), (f"icon_{size}x{size}@2x.png", 2 * size)):
            run("sips", "-z", str(pixels), str(pixels), picture, "--out", os.path.join(iconset, name))
    run("iconutil", "-c", "icns", iconset, "-o", target)


def write(root, name, content):
    target = os.path.join(root, name)
    os.makedirs(os.path.dirname(target), exist_ok=True)
    with open(target, "wb") as file:
        file.write(content)
    print("wrote " + name)
    return target


def draw_the_svg_and_make_the_icons_from_it(root, drawing_only):
    drawing = write(root, "artwork/app_icon.svg", A_FOLDER_AND_ITS_COPY.encode())
    write(root, ".idea/icon.svg", A_FOLDER_AND_ITS_COPY.encode())
    if drawing_only:
        return
    with tempfile.TemporaryDirectory() as workshop:
        picture = write(root, "src/main/composeResources/drawable/app_icon.png", square_picture_of(drawing, workshop))
        mac_icon_of(picture, os.path.join(root, "artwork/MoniCopy.icns"), workshop)
        print("wrote artwork/MoniCopy.icns")
        write(root, "artwork/MoniCopy.ico", windows_icon_of(picture, workshop))
        write(
            root,
            "src/main/composeResources/drawable/artwork_no_background.png",
            smaller_picture_of(picture, ABOUT_PICTURE_SIZE, "Lanczos", workshop),
        )


arguments = sys.argv[1:]
drawing_only = "--drawing-only" in arguments
target_directories = [argument for argument in arguments if argument != "--drawing-only"]
draw_the_svg_and_make_the_icons_from_it(target_directories[0] if target_directories else ROOT, drawing_only)
