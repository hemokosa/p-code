// livepad.scd - a minimal live-coding editor for languages hosted in sclang.
// Evaluate this file in the SuperCollider IDE, or run: sclang livepad.scd
//
//   Cmd+Enter         run the block around the cursor (blocks end at a blank line)
//   Cmd+Shift+Enter   layer it on top of what is playing
//   Cmd+Option+Enter  play it once over what is playing
//   Cmd+.             stop
//   Cmd+C, Cmd+X      copy, cut as plain text
(
var langs, lang, win, text, status, units, block, run, copy, cut;

// A language is six functions. Add an entry to add a language.
langs = (
	pcode: (                                  // the text itself is the program
		boot:   { Server.default.waitForBoot { PCode.setup } },
		eval:   { |src| PCode.go(src) },
		layer:  { |src| PCode.add(src) },
		once:   { |src| PCode(src).play },
		stop:   { PCode.hush },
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

// The run of non-blank lines that contains the cursor, or nil.
block = { |str, pos|
	var at = 0, start = 0, end = 0, lines = List.new, found;
	(str ++ "\n\n").split($\n).do { |line|
		var n = line.inject(0) { |sum, c| sum + units.(c) };
		if (line.every { |c| c.isSpace }) {
			if (lines.notEmpty and: { pos >= start } and: { pos <= end }) {
				found = lines.join("\n") };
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
	.palette_(QPalette.dark.base_(Color.black).baseText_(Color.white))
	.enterInterpretsSelection_(false)         // or Cmd+Enter also runs it as sclang
	.usesTabToFocusNextView_(false)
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
	{ true } { nil };                         // everything else is ordinary typing
};

SkipJack({
	status.string = lang[\status].value.asString.tr($\n, $ ).keep(100)
}, 0.1, { win.isClosed });
win.onClose = { lang[\stop].value };
win.front;
text.focus;
lang[\boot].value;
)
