/*
    P-Code Continuo - Live Coding Language for SuperCollider

    Named for the basso continuo: the part that plays from the first bar
    to the last without stopping. The class is still PCode.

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

// ===== Swapping code while it plays =====
// Evaluating go() during a performance does NOT cut the sound:
//   old code keeps playing
//     -> new code fully expanded and tokenized
//     -> if playable, takes over at the next cycle boundary
//     -> the outgoing note is released after the new one is sounding
//
// EVALUATE THESE ONE LINE AT A TIME (Cmd+Enter on each), listening in
// between. Running them as a block just means "the last one" - there is no
// boundary to wait for when the calls arrive milliseconds apart.

PCode.go("2_441~~~~");             // a 2.0 second cycle. Let it play.
PCode.go("2_882NNNN");             // now: the switch lands on the next boundary
PCode.go("2_1323[[[[");            // again, after listening for a moment

PCode.hush;                        // <- evaluate on its own, when done

// Code producing no events is refused; the performance continues
PCode.go("441~");
PCode.swap("?~N");                 // -> false, 441~ keeps playing
PCode.swap("882N");                // -> true, at the next boundary

PCode.hush;

// cut() does not wait for a boundary
PCode.go("2_441~~~~");
PCode.cut("2_882NNNN");            // replaces immediately, mid-pattern

PCode.hush;

// ===== Quick start =====

PCode.go("441~");                  // sine wave 441Hz (looped)
PCode.go("882NNNNNNNNN");          // sawtooth wave 882Hz
PCode.go("11025[[[[[");            // square wave, folded to 5512.5Hz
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

// ===== Self-Modification =====
// The running code is a genome. It mutates every loop.
// Watch the post window: the genome is printed each generation.

// Self-quote: & inserts the genome at its own position
PCode("441~&").expanded;           // -> "441~441~"
PCode("<44~&>").expanded;          // -> "44~44~44~44~44~44~"

// Point mutation. Bracket nesting sets the mutation rate.
PCode.go("441<~=!>");              // 1 mutation per generation
PCode.go("441<~=<!>>");            // 2 per generation
PCode.go("441<<<~=!>>>");          // 8 per generation - fast drift

// Mutation preserves symbol class: rhythm survives, pitch/timbre drift
// 441<~=!>  ->  461<^=!>  ->  461<[=!>  ->  465>[=!>  ->  034>[=!>

// Duplication: the motif elaborates itself
PCode.go("441~=$");                // 441~=$ -> 44141~=$ -> 4414141~=$ ...

// Deletion: the genome erodes (and may lose its own mutator)
PCode.go("441<~=!%>");

// Text drifts into music
PCode.go("Hello!");                // Hello! -> H=ll=! -> =~ll=! -> =~=^=!

// Self-quote + mutation: the genome copies and diverges
PCode.go("441<~=&!>");

// Regex + self-modification together
PCode.go("(441|882)<~=!>");

PCode.hush;

// Inspect and control the lineage
PCode.go("441<~=!>");
PCode.current.source;              // current genome
PCode.current.generation;          // generation count
PCode.current.verbose = false;     // stop printing each generation
PCode.current.reset;               // rewind to the original code
PCode.current.dump;                // full state
PCode.hush;

// ===== Replication & Population =====

// Layer voices by hand
PCode.add("441~~==");
PCode.add("882^^==");
PCode.add("220NN==");
PCode.status;                      // list the living voices
PCode.go("100[[==");               // replaces them all with one
PCode.hush;

// ':' spawns a mutated copy. Replication is imperfect, so ':' alone
// is enough to found a diverging population.
PCode.maxVoices = 6;
PCode.go("441~~=:");
PCode.status;                      // fills to 6 variants, then holds
PCode.hush;

// Settled population that keeps drifting
PCode.go("441<~=!:>");
PCode.status;
PCode.hush;

// Turnover: the oldest voice retires so births never fail.
// Lineages churn - within seconds nothing resembles the original.
PCode.turnover = true;
PCode.go("441~~=:");
PCode.status;
PCode.hush;
PCode.turnover = false;
PCode.maxVoices = 8;

// ===== Interpreter Modification =====

// '_' reads the register as steps per second
PCode.go("4_441~");                // 250ms steps
PCode.go("30_441~");               // 33.3ms (the default)
PCode.go("120_441~");              // 8.3ms
PCode.go("441~~~8_441~~~");        // fast, then slow
PCode.hush;

// ';' reads the register as amplitude (0-1)
PCode.go("0.1;441~~0.8;441~~");

// '_' and ';' read the shared register and hand it back, so a directive
// never costs you the pitch that was already there
PCode("441~0.5;~").dump;           // both ~ are 441Hz, the second at amp 0.5
PCode("0.5;441~~").dump;           // same result written the other way

// '?XY' rebinds symbol X to behave as Y for the rest of the generation
PCode("441~~?~N441~~").dump;       // sine, then sawtooth
PCode("?~[?[~441~[").dump;         // swap ~ and [
PCode.hush;

// Per-voice tempo => polyrhythm
PCode.add("6_441~=");
PCode.add("10_882^=");
PCode.add("15_220N=");
PCode.hush;

// All three mechanisms in one genome:
// tempo 8/s, drifting, and replicating
PCode.maxVoices = 4;
PCode.go("8_441<~=!:>");
PCode.status;
PCode.hush;
PCode.maxVoices = 8;

// ===== Articulation (continuous vs. intermittent) =====
// A step is 1/30s, so "441~" is one event repeated every loop. Whether
// that is one unbroken tone or 30 attacks per second is a setting.

PCode.go("441~");                  // \tie (default): one continuous sine

PCode.articulation = \pluck;       // every step re-envelopes itself
PCode.go("441~");                  // ...the original, intermittent character

PCode.articulation = \tie;         // back to continuous
PCode.go("441~");
PCode.hush;

// The same choice can be written in the code: |p |t |g
// It overrides the class setting for that generation only.
PCode.go("|p 441~");               // plucked, whatever the class setting is
PCode.go("|t441~");                // tied
PCode.go("|g441~");                // glided
PCode.go("441~~|p441~~|g441~~");   // switch partway through
PCode.hush;

// Per voice, so layers can have different textures
PCode.add("|g20<<<<<<<*1.1~~>>>>");  // smooth rising sweep
PCode.add("|p441<~=>");              // crisp rhythm over it
PCode.hush;

// Rests are how you separate notes - that works in every mode
PCode.go("441~~==441~~==");

// Without a rest, a pitch change re-attacks under \tie, glides under \glide
PCode.articulation = \tie;
PCode.go("200<<<<<+10~>>>>");      // stepped sweep
PCode.articulation = \glide;
PCode.go("200<<<<<+10~>>>>");      // smooth sweep, one oscillator throughout
PCode.hush;
PCode.articulation = \tie;

// ===== Error Recovery =====
// P-Code has no errors - and no silence either. Typos that used to
// produce nothing audible are now inferred back into sound.

// Typos that used to fall silent
PCode.go("~~~~");                  // forgot the frequency  -> 441Hz
PCode.go("0~~~~");                 // frequency typed as 0  -> 441Hz
PCode.go("4410000~~");             // one zero too many     -> folded to 8613Hz
PCode.go("0.5~~");                 // decimal slipped       -> folded to 64Hz
PCode.go("441~0.5;~~");            // ';' only takes the level -> stays at 441Hz
PCode.go("441-441~~");             // arithmetic hit zero   -> 441Hz
PCode.hush;

// Octave folding keeps the pitch class: a mistyped digit moves the
// note an octave, it does not remove it
PCode("441~").dump;
PCode("4410~").dump;
PCode("44100~").dump;              // folded down to 5512.5Hz

// Sweeps no longer run out of hearing - they wrap and rise forever
PCode.go("20<<<<<<<*1.1~~>>>>");   // endless rising sweep
PCode.go("20000<<<<<<</1.1~~>>>"); // endless falling sweep
PCode.hush;

// The audible band is a live parameter: narrow it into a register
PCode.minFreq = 200;
PCode.maxFreq = 400;
PCode.go("<<50~441~1764~11025~>>");  // everything lands in 200-400Hz
PCode.hush;
PCode.minFreq = 50;
PCode.maxFreq = 10000;

// Glyphs are read as the waveform they resemble
PCode("Hello, world!").dump;       // a melody, not a noise burst
PCode("SOS").dump;                 // S and O are round -> sine
PCode("#@").dump;                  // resembles nothing -> still noise
PCode.go("supercollider");
PCode.hush;

// Brackets balance from whichever side is missing
PCode("441<~=").expanded;          // -> "441~=~=" closed at the end
PCode("441~=>").expanded;          // -> "441~=441~=" opened at the head

// A dangling operator reuses the most recent number
PCode("441+~").dump;               // 441+441 -> 882Hz
PCode("441/~").dump;               // 441/441 = 1 -> folded up to 64Hz
PCode("441-~").dump;               // 0 -> falls back to the remembered pitch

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
