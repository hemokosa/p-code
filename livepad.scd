// livepad.scd - a minimal live-coding editor for languages hosted in sclang.
// Evaluate this file in the SuperCollider IDE, or run: sclang livepad.scd
//
//   Cmd+Enter         run the block around the cursor (blocks end at a blank line)
//   Cmd+Shift+Enter   layer it on top of what is playing
//   Cmd+Option+Enter  play it once over what is playing
//   Cmd+.             stop
//   Cmd+Z             undo (with Shift, redo)
//   Cmd+C, Cmd+X      copy, cut as plain text
(
var langs, lang, win, text, status, units, chars, blocks, block, run, copy, cut;
var idle = Color.gray(0.45), show, shown;
var note, travel, past = List.new, future = List.new, last = "", edited = 0;

// A language is six functions. Add an entry to add a language. An optional
// seventh, playing, lists the texts that are sounding, to be shown in white.
langs = (
	pcode: (                                  // the text itself is the program
		boot:   { Server.default.waitForBoot { PCode.setup } },
		eval:   { |src| PCode.go(src) },
		layer:  { |src| PCode.add(src) },
		once:   { |src| PCode(src).play },
		stop:   { PCode.hush },
		playing: { PCode.population.collect { |v| v.code }.asArray },
		status: {                             // the running genome -> what is queued
			var v = PCode.current;
			if (v.isNil) { "-" } {
				v.source ++ if (v.pending.isNil) { "" } { "   ->   " ++ v.pending.code }
			}
		}
	),
	matrix: (                                 // the text is SuperCollider code
		boot:   {
			"~/GitHub/MatrixHarmony/MatrixHarmonyLib.scd".standardizePath.load;
			thisProcess.interpreter.interpret("m.boot");
		},
		eval:   { |src| thisProcess.interpreter.interpretPrint(src) },
		layer:  { |src| thisProcess.interpreter.interpretPrint(src) },
		once:   { |src| thisProcess.interpreter.interpretPrint(src) },
		stop:   { thisProcess.interpreter.interpret("p !? { p.end(2) }") },
		status: { Server.default.numSynths.asString ++ " synths" }
	)
);
lang = langs[\pcode];                         // <- choose the language here

// The text view counts UTF-16 units, SuperCollider strings count bytes. Without
// this, one Japanese comment shifts the cursor position of everything below it.
units = { |c|
	var b = c.ascii & 255;
	if ((b & 192) == 128) { 0 } { if (b >= 240) { 2 } { 1 } }
};

// It counts that way when it reports a position. When it is given one, it
// counts an emoji as a single step.
chars = { |c| units.(c).min(1) };

// Every run of non-blank lines, as [start, size, text], in the given count.
blocks = { |str, count|
	var at = 0, start = 0, end = 0, lines = List.new, found = List.new;
	(str ++ "\n\n").split($\n).do { |line|
		var n = line.inject(0) { |sum, c| sum + count.(c) };
		if (line.every { |c| c.isSpace }) {
			if (lines.notEmpty) { found.add([start, end - start, lines.join("\n")]) };
			lines = List.new;
			start = at + n + 1;
		} {
			lines.add(line);
			end = at + n;
		};
		at = at + n + 1;
	};
	found
};

// The block that contains the cursor, or nil.
block = { |str, pos|
	blocks.(str, units)
		.detect { |b| (pos >= b[0]) and: { pos <= (b[0] + b[1]) } } !? { |b| b[2] }
};

// White is what is sounding, gray is everything else. A block is white only
// while it reads exactly like the code being played, so an edit stays gray
// until it is run and heard.
show = {
	var str = text.string, now = lang[\playing].value;
	if (now.notNil and: { [str, now] != shown }) {
		shown = [str, now];
		text.setStringColor(idle, 0, str.inject(0) { |sum, c| sum + chars.(c) });
		blocks.(str, chars).do { |b|
			if (now.includesEqual(b[2])) { text.setStringColor(Color.white, b[0], b[1]) }
		};
	}
};

// Qt records a colour change as an edit to undo, so its history is switched
// off and livepad keeps its own: one entry for each burst of typing.
note = {
	var str = text.string, now = Main.elapsedTime;
	if (str != last) {
		if ((now - edited) > 0.6) { past.add(last) };
		last = str;
		edited = now;
		future.clear;
	}
};
travel = { |from, to|
	var letters, old, new, i = 0, j = 0, shared;
	note.value;
	if (from.notEmpty) {
		letters = { |str|
			var out = List.new;
			str.do { |c|
				if (chars.(c) == 0) { out.add(out.pop ++ c) } { out.add(c.asString) } };
			out
		};
		to.add(last);
		old = letters.(last);
		last = from.pop;
		new = letters.(last);
		edited = 0;                           // the next edit starts a new entry
		// Replace only what differs: setting the whole text scrolls to the top.
		shared = old.size.min(new.size);
		while { (i < shared) and: { old[i] == new[i] } } { i = i + 1 };
		while { (j < (shared - i)) and: { old[old.size - 1 - j] == new[new.size - 1 - j] } } {
			j = j + 1 };
		text.setString(new.drop(i).drop(j.neg).join, i, old.size - i - j);
		if (text.string != last) { text.string = last };   // combined emoji miscount
		text.select(new.size - j, 0);
		show.value;
	}
};

run = { |how|
	var src = if (text.selectionSize > 0) { text.selectedString }
		{ block.(text.string, text.selectionStart) };
	src !? {
		text.background = Color.gray(0.25);   // flash first: src may throw
		{ if (win.isClosed.not) { text.background = Color.black } }.defer(0.1);
		lang[how].value(src);
	};
};

// Qt's own copy puts the font, size and colours on the clipboard as well, so
// hand the bare characters to macOS instead.
copy = {
	var out;
	if (text.selectionSize > 0) {
		out = Pipe("LC_CTYPE=UTF-8 pbcopy", "w");
		out.write(text.selectedString);
		out.close;
	}
};
cut = { if (text.selectionSize > 0) { copy.value; text.selectedString = "" } };

win = Window("livepad", Rect(200, 200, 900, 560)).background_(Color.black);
text = TextView().font_(Font("Menlo", 24)).tabWidth_(40)
	.palette_(QPalette.dark.base_(Color.black)
		.baseText_(if (lang[\playing].isNil) { Color.white } { idle }))
	.enterInterpretsSelection_(false)         // or Cmd+Enter also runs it as sclang
	.usesTabToFocusNextView_(false)
	.setProperty(\undoRedoEnabled, false)    // see note
	.setProperty(\acceptRichText, false);     // pasting drops formatting too
text.setContextMenuActions(                   // the built-in menu copies with format
	MenuAction("Cut", { cut.value }),
	MenuAction("Copy", { copy.value }),
	MenuAction("Paste", { text.invokeMethod(\paste) })
);
status = StaticText().font_(Font("Menlo", 14)).stringColor_(Color.gray);
win.layout = VLayout(text, status).margins_(12);

text.keyDownAction = { |view, char, mods, unicode, keycode, key|
	var enter = (key == 16r01000004) or: { key == 16r01000005 };
	case
	{ mods.isCmd and: enter } {
		run.(case { mods.isAlt } { \once } { mods.isShift } { \layer } { true } { \eval });
		true
	}
	{ mods.isCmd and: { key == 46 } } { lang[\stop].value; true }     // .
	{ mods.isCmd and: { key == 67 } } { copy.value; true }            // C
	{ mods.isCmd and: { key == 88 } } { cut.value; true }             // X
	{ mods.isCmd and: { key == 90 } } {                               // Z
		if (mods.isShift) { travel.(future, past) } { travel.(past, future) };
		true
	}
	{ true } { nil };                         // everything else is ordinary typing
};

SkipJack({
	note.value;
	show.value;
	status.string = lang[\status].value.asString.tr($\n, $ ).keep(100)
}, 0.1, { win.isClosed });
win.onClose = { lang[\stop].value };
win.front;
text.focus;
lang[\boot].value;
)
