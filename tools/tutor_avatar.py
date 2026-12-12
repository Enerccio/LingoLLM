#!/usr/bin/env python3
"""
Makes the tutor's Rive file, lingollm/src/main/frontend/avatars/tutor.riv, from the community file it is based on
(lingollm/src/avatars/talk-move-breathe.riv, see the README there), and lists the objects of a Rive file.

    python3 tools/tutor_avatar.py                          # source -> tutor.riv
    python3 tools/tutor_avatar.py --accent '#2f6fc9'       # ... with another colour of the sweater and the letters
    python3 tools/tutor_avatar.py --dump FILE.riv          # the objects of every artboard as a tree
    python3 tools/tutor_avatar.py --dump FILE.riv --all    # ... with vertices, keyframes and the rest

The changes (each checked, the script stops when the file is not what it expects):

- the play and pause buttons of the author's demo (the targets of the listeners 'play' and 'pause') are hidden;
- the background (the artboard's fill and its rectangles) is transparent, so the tutor stands on the page;
- the joysticks Head_ctl and Eyebrow_ctl drive the empty timeline instead of head-LR / head-TB and eyebrows-LR /
  eyebrows-TB, so the page can set those timelines itself (lingo-avatar.js: nodding, shaking the head, the brows);
  idle, speeking and big-smile keep everything else (breathing, blinking, the mouth, the arms);
- with --accent, the red of the sweater and of the letters she speaks (#c9002f) becomes the given colour.

A .riv file is a header (with a table of the field types of properties a runtime may not know) and a list of objects:
a type key, then (property key, value) pairs ended by 0. The field types of the properties come from Rive's runtime
(MIT, github.com/rive-app/rive-runtime, include/rive/generated, at commit d3a30b84 of 2026-12-12); a file written by a
newer editor with properties missing from the table still loads when the header lists them.
"""
import argparse
import struct
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "lingollm" / "src" / "avatars" / "talk-move-breathe.riv"
TARGET = ROOT / "lingollm" / "src" / "main" / "frontend" / "avatars" / "tutor.riv"
MAIN_ARTBOARD = "Main_new 2"
ACCENT = 0xFFC9002F

# field types by property key: u = varuint (uint, id, int), d = float32, s = string or bytes, b = bool, c = colour
FIELD_TYPES = {
    "u": (
        "5 23 40 48-49 51 53 56-57 59-61 67-69 92-93 95 102-103 110-113 117-122 125 128-129 136 149 151-152 "
        "155-156 158 160 165 167-168 171 173 175 178-180 195 197-198 204 206 210 218 221-222 224-225 227-228 "
        "236-237 240 249 269-273 279 281 284 287 289 296 298 301-302 312-313 316 320 325-326 335 349-350 "
        "356-357 377-378 389 392-393 399-400 405 408 412 414-415 418 446 449-450 452-455 459-460 466 468 470 "
        "487 489-490 493-494 535-538 546 549-550 554 560 565-566 574 577 583 586-587 589-591 596-599 604-605 "
        "607-632 637 650 653 655-656 660 665-669 672-673 677 679 682-683 685-687 689 705 708-709 713-715 722 "
        "725-727 731 743 745-748 757-758 764-765 775-776 778 800 814 816 823-824 835 846 848 858 862 870 "
        "872-876 887 892-893 912 922 930-932 934-935 952 956-957 962 965-966 971-974 977-978 980-982 986-988 "
        "998 1010-1011 1015 1018-1022 1026-1028 1033 1045-1050 1059 1061-1062 1064 1068 1073-1078 1087 1094 "
        "1125 1127 1129 1132 1137-1138 1148-1149 1152 "
    ),
    "d": (
        "7-18 20-21 24-26 31 33-35 39 42 46-47 58 63-66 70 79-87 89-91 96-101 104-109 114-116 123-124 126-127 "
        "140 157 161-163 166 172 177 182-187 199-200 202 207-208 215-216 229 239 243 274 285-286 288 292 297 "
        "299-300 303-308 317-319 321-324 327-332 334 336-340 363 366-373 380-381 390 406-407 410-411 416-417 "
        "448 458 462-465 483 498-519 523-524 530 575 592 636 640-645 652 663-664 675 681 690 692 697-700 "
        "706-707 716-719 728-730 749-751 756 759-763 777 781 783-786 806-811 818 859-860 864-865 888-889 894 "
        "907-908 975-976 1023-1024 1029 1040-1041 1057-1058 1063 1065-1067 1069-1071 1103-1107 1144-1146 "
        "1150-1151 "
    ),
    "s": (
        "4 55 138 203 212 223 246 248 268 280 359 362 481-482 485-486 557 561 572 578-579 582 588 635 654 662 "
        "711 744 766 817 866 868 871 911 920 926 963 983-985 1124 1126 1128 1135-1136 "
    ),
    "b": (
        "32 41 50 62 94 141 164 174 181 188-194 196 201 238 245 315 333 364-365 376 419-420 451 456-457 461 "
        "467 541 593 606 634 639 647 676 691 693 703 724 734 752 770 779 782 850-851 891 895 914 921 953-955 "
        "979 989-997 1000-1009 1014 1025 1095 1098-1099 "
    ),
    "c": (
        "37-38 88 447 555 638 651 836 "
    ),
}

# type keys
ARTBOARD, NODE, SHAPE, ELLIPSE, RECTANGLE, SOLID_COLOR, FILL = 1, 2, 3, 4, 7, 18, 20
LINEAR_ANIMATION, KEYED_OBJECT, STATE_MACHINE, LISTENER_SINGLE, JOYSTICK = 31, 25, 53, 114, 148
# property keys
NAME, PARENT_ID, OPACITY, COLOR_VALUE, ANIMATION_NAME = 4, 5, 18, 37, 55
COMPONENT_NAME, LISTENER_TARGET, JOYSTICK_X_ID, JOYSTICK_Y_ID = 138, 224, 301, 302


def field_types():
    types = {}
    for kind, ranges in FIELD_TYPES.items():
        for part in ranges.split():
            first, _, last = part.partition("-")
            for key in range(int(first), int(last or first) + 1):
                types[key] = kind
    return types


def read_varuint(data, i):
    result = shift = 0
    while True:
        byte = data[i]
        i += 1
        result |= (byte & 0x7F) << shift
        shift += 7
        if byte < 0x80:
            return result, i


def varuint(value):
    out = bytearray()
    while True:
        byte = value & 0x7F
        value >>= 7
        if value:
            out.append(byte | 0x80)
        else:
            out.append(byte)
            return bytes(out)


class Prop:
    def __init__(self, key, kind, raw, value):
        self.key, self.kind, self.raw, self.value = key, kind, raw, value

    def set(self, value):
        self.value = value
        if self.kind == "u":
            self.raw = varuint(value)
        elif self.kind == "d":
            self.raw = struct.pack("<f", value)
        elif self.kind == "c":
            self.raw = struct.pack("<I", value)
        else:
            raise ValueError(f"can't set a property of type {self.kind}")


class Obj:
    def __init__(self, type_key, props):
        self.type, self.props = type_key, props

    def get(self, key, default=None):
        for prop in self.props:
            if prop.key == key:
                return prop.value
        return default

    def set(self, key, kind, value):
        for prop in self.props:
            if prop.key == key:
                prop.set(value)
                return
        prop = Prop(key, kind, b"", None)
        prop.set(value)
        self.props.append(prop)

    @property
    def name(self):
        for key in (NAME, ANIMATION_NAME, COMPONENT_NAME):
            value = self.get(key)
            if value is not None:
                return value.decode("utf-8", "replace")
        return ""


class RiveFile:
    def __init__(self, data):
        if data[:4] != b"RIVE":
            raise ValueError("not a Rive file")
        i = 4
        major, i = read_varuint(data, i)
        _minor, i = read_varuint(data, i)
        _file_id, i = read_varuint(data, i)
        if major != 7:
            raise ValueError(f"Rive format {major} is not supported (7 is)")
        keys = []
        while True:
            key, i = read_varuint(data, i)
            if key == 0:
                break
            keys.append(key)
        types = field_types()
        header_types = {}
        bits = 8
        for key in keys:
            if bits == 8:
                current = struct.unpack_from("<I", data, i)[0]
                i += 4
                bits = 0
            header_types[key] = "udsc"[(current >> bits) & 3]
            bits += 2
        self.header = data[:i]
        self.objects = []
        while i < len(data):
            type_key, i = read_varuint(data, i)
            props = []
            while True:
                key, i = read_varuint(data, i)
                if key == 0:
                    break
                kind = types.get(key) or header_types.get(key)
                if kind is None:
                    raise ValueError(f"property {key} of an object of type {type_key} has no known type")
                start = i
                if kind == "u":
                    value, i = read_varuint(data, i)
                elif kind == "b":
                    value, i = data[i] == 1, i + 1
                elif kind == "d":
                    value, i = struct.unpack_from("<f", data, i)[0], i + 4
                elif kind == "c":
                    value, i = struct.unpack_from("<I", data, i)[0], i + 4
                else:
                    length, i = read_varuint(data, i)
                    value, i = data[i:i + length], i + length
                props.append(Prop(key, kind, data[start:i], value))
            self.objects.append(Obj(type_key, props))

    def write(self):
        out = bytearray(self.header)
        for obj in self.objects:
            out += varuint(obj.type)
            for prop in obj.props:
                out += varuint(prop.key) + prop.raw
            out += varuint(0)
        return bytes(out)

    def artboards(self):
        """(name, components, animations): the objects of each artboard, indexed as the runtime does."""
        result = []
        for obj in self.objects:
            if obj.type == ARTBOARD:
                result.append((obj.name, [obj], []))
            elif result:
                if obj.type in (LINEAR_ANIMATION, STATE_MACHINE):
                    result[-1][2].append([obj])
                elif result[-1][2]:
                    result[-1][2][-1].append(obj)
                else:
                    result[-1][1].append(obj)
        return result

    def artboard(self, name):
        for artboard in self.artboards():
            if artboard[0] == name:
                return artboard
        raise ValueError(f"no artboard {name!r}")


def children(components, index):
    return [i for i, obj in enumerate(components) if i and obj.get(PARENT_ID, 0) == index]


def hide_demo_buttons(components, animations):
    targets = [obj.get(LISTENER_TARGET) for group in animations for obj in group
               if obj.type == LISTENER_SINGLE and obj.name in ("play", "pause")]
    if len(targets) != 2:
        raise ValueError("the listeners 'play' and 'pause' are not there")
    parents = {components[target].get(PARENT_ID, 0) for target in targets}
    if len(parents) != 1 or 0 in parents:
        raise ValueError("the buttons of the demo are not in one group")
    group = parents.pop()
    components[group].set(OPACITY, "d", 0.0)
    print(f"  hid the demo buttons (group {group})")


def transparent_background(components):
    for i in children(components, 0):
        obj = components[i]
        if obj.type == FILL:
            for j in children(components, i):
                if components[j].type == SOLID_COLOR:
                    components[j].set(COLOR_VALUE, "c", 0)
                    print("  made the artboard's fill transparent")
        elif obj.type == SHAPE and any(components[j].type == RECTANGLE for j in children(components, i)):
            obj.set(OPACITY, "d", 0.0)
            print(f"  hid the background rectangle {obj.name or i}")


def free_joysticks(components, animations, names):
    empty = [k for k, group in enumerate(a for a in animations if a[0].type == LINEAR_ANIMATION)
             if not any(obj.type == KEYED_OBJECT for obj in group)]
    if not empty:
        raise ValueError("the artboard has no empty timeline")
    for name in names:
        joystick = [obj for obj in components if obj.type == JOYSTICK and obj.name == name]
        if len(joystick) != 1:
            raise ValueError(f"no joystick {name!r}")
        joystick[0].set(JOYSTICK_X_ID, "u", empty[0])
        joystick[0].set(JOYSTICK_Y_ID, "u", empty[0])
        print(f"  joystick {name} drives the empty timeline {empty[0]}")


def recolor(rive, old, new):
    count = 0
    for obj in rive.objects:
        if obj.type == SOLID_COLOR and obj.get(COLOR_VALUE) == old:
            obj.set(COLOR_VALUE, "c", new)
            count += 1
    print(f"  {count} fills #{old & 0xFFFFFF:06x} -> #{new & 0xFFFFFF:06x}")


def dump(rive, everything):
    detail = (ARTBOARD, NODE, SHAPE, ELLIPSE, RECTANGLE, SOLID_COLOR, FILL, JOYSTICK, 92, 134, 24, 17, 22, 19)
    for name, components, animations in rive.artboards():
        print(f"artboard {name!r}")

        def show(index, depth):
            obj = components[index]
            if everything or obj.type in detail:
                values = {prop.key: (f"#{prop.value:08x}" if prop.kind == "c" else prop.value)
                          for prop in obj.props if prop.key not in (NAME, PARENT_ID) and prop.kind != "s"}
                print(f"{'  ' * depth}{index} type {obj.type} {obj.name!r} {values}")
            for child in children(components, index):
                show(child, depth + 1)

        show(0, 1)
        for k, group in enumerate(animations):
            keyed = sum(1 for obj in group if obj.type == KEYED_OBJECT)
            kind = "state machine" if group[0].type == STATE_MACHINE else "animation"
            print(f"  {kind} {k} {group[0].name!r} ({keyed} keyed objects)")


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("--source", type=Path, default=SOURCE)
    parser.add_argument("--target", type=Path, default=TARGET)
    parser.add_argument("--accent", help="the colour of the sweater and the letters, #rrggbb")
    parser.add_argument("--dump", type=Path, metavar="FILE", help="list the objects of a Rive file")
    parser.add_argument("--all", action="store_true", help="with --dump: every object")
    args = parser.parse_args()
    if args.dump:
        dump(RiveFile(args.dump.read_bytes()), args.all)
        return
    rive = RiveFile(args.source.read_bytes())
    if rive.write() != args.source.read_bytes():
        sys.exit("the file does not read back as it was: the table of field types is out of date")
    _, components, animations = rive.artboard(MAIN_ARTBOARD)
    print(f"{args.source.name}:")
    hide_demo_buttons(components, animations)
    transparent_background(components)
    free_joysticks(components, animations, ("Head_ctl", "Eyebrow_ctl"))
    if args.accent:
        recolor(rive, ACCENT, 0xFF000000 | int(args.accent.lstrip("#"), 16))
    data = rive.write()
    RiveFile(data)
    args.target.parent.mkdir(parents=True, exist_ok=True)
    args.target.write_bytes(data)
    print(f"wrote {args.target.relative_to(ROOT) if args.target.is_relative_to(ROOT) else args.target}")


if __name__ == "__main__":
    main()
