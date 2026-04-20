/*
    P-Code - Live Coding Language for SuperCollider

    Installation:
    1. Copy PCode.sc to your SuperCollider Extensions folder
       (Menu: File > Open user support directory > Extensions)
    2. Recompile class library (Cmd+Shift+L / Ctrl+Shift+L)
    3. Open this file in SuperCollider IDE
    4. Evaluate the setup block below, then start live coding!

    See LANGSPEC.md for the full language specification.
*/

// ===== Setup (evaluate this block first) =====
(
s.waitForBoot {
    PCode.setup;
};
)

// ===== Quick start =====

PCode.go("441~");                  // sine wave 441Hz (looped)
PCode.go("882NNNNNNNNN");          // sawtooth wave 882Hz
PCode.go("11025[[[[[");            // square wave 11025Hz
PCode.go("123.456^^^^");           // triangle wave 123.456Hz
PCode.hush;                        // stop

// ===== Repeat =====

PCode.go("882<N>");                // 2x repeat
PCode.go("882<<N>>");              // 4x repeat
PCode.go("882<<<N>>>");            // 8x repeat
PCode.go("882<<<<N>>>>");          // 16x repeat
PCode.go("882<<<<N>");             // same (auto-complete brackets)

// Intermittent noise
PCode.go("<<<<#=>>>>");

PCode.hush;

// ===== Arithmetic =====

// 1550Hz square wave: 44100/7/5/2/3*5+1000-500 = 1550
PCode.go("44100/7/5/2/3*5+1000-500[[[[");

// Alternating 441Hz and 882Hz sine waves
PCode.go("<<<<441~~==+441~~==>>>");

// Same pattern written differently
PCode.go("882<<<-441~~==+441~~==>>>");
PCode.go("<<<<441~~==*2~~==>>>");

PCode.hush;

// ===== Sweeps =====

// Sine wave sweep (linear, ascending)
PCode.go("100<<<<<<<<<+10~>>>>>>");

// Sine wave sweep (logarithmic, ascending)
PCode.go("20<<<<<<<*1.1~~>>>>");

// Sine wave sweep (logarithmic, descending)
PCode.go("20000<<<<<<</1.1~~>>>");

PCode.hush;

// ===== Regex (Regular Expression) =====
// Use (regex) to generate random P-Code patterns.
// The regex is re-expanded each loop, creating evolving patterns.

// Random wave type: sine or triangle
PCode.go("441([~^])");

// Random wave from all types (each loop different)
PCode.go("441([~^N[])");

// Random rhythm: 8 random sine/rest events
PCode.go("441([~=]{8})");

// Random frequency selection
PCode.go("(441|882|1323)<<<~>>>");

// Generate a random 3-digit frequency
PCode.go("(\\d{3})~~~~~");

// Character range: random digit 1-9 for frequency multiplier
PCode.go("441*([1-9])~~~~~");

// Any P-Code symbol with . (dot)
PCode.go("441(.{16})");

// Optional element: 50% chance of rest
PCode.go("441<<<~=?>>>");

// Variable repetition with + (1-16x) and * (0-16x)
PCode.go("441([~=]+)");

// Combine regex with brackets: different random pattern each loop
PCode.go("<<<441([~=]{4})>>>");

// Complex rhythmic pattern with alternation
PCode.go("(441~~==|882^^^^|1323[[==)");

// Stochastic melody
PCode.go("(220|330|440|550|660)([~^]{2})==");

PCode.hush;

// ===== Sample Code =====

// Rhythmic pattern
PCode.go("<200N==<<<=50^==><<=800~>2000[>>=*==>>>");

// Looks like a formula
PCode.go("<<<<100+100=200~>>>");

// Hello, world! (all unknown chars become noise)
PCode.go("Hello, world!");

// Code of silence
PCode.go("@<<<<<<<<<<=>>>>>>@");

// SOS distress signal
PCode.go("<<[[==[[==[[==[[[[[[==[[[[[[==[[[[[[==[[==[[==[[========>>");

PCode.hush;

// ===== Settings =====

PCode.stepDur;                     // get step duration (default: 1/30 sec)
PCode.stepDur = 1/60;              // faster playback
PCode.stepDur = 1/30;              // reset to default
PCode.stepDur = 1;

PCode.defaultAmp;                  // get amplitude (default: 0.3)
PCode.defaultAmp = 0.5;            // louder
PCode.defaultAmp = 0.3;            // reset

// ===== Debug =====

PCode("<<<<441~~==*2~~==>>>").dump;
PCode("441([~^N[]{4})").dump;      // shows one example expansion

// ===== Play once (no loop) =====

PCode("441~~~~~").play;
