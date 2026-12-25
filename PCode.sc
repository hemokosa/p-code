// P-Code Continuo
//
// Named for the basso continuo: the part that plays from the first bar to
// the last without stopping. The class name stays PCode - this is P-Code
// grown up, not a different language.

PCode {
    classvar <version;
    classvar <current;
    classvar <population;
    classvar <>maxVoices;
    classvar <>maxSpawnPerGen;
    classvar <>turnover;
    classvar <>stepDur;
    classvar <>defaultAmp;
    classvar <>articulation;
    classvar maxExpansion;
    classvar dotChars;
    classvar selfOps, mutClasses, maxMutations, maxGenome;
    classvar <>minFreq, <>maxFreq, <>defaultFreq;
    classvar glyphMap, waveChars;
    classvar <group;

    var <code, <expanded, <events;
    var routine, <isPlaying, <isLooping;
    var <hasRegex;
    var <source, <generation, <isSelfMod, <>verbose;
    var heldSynth, heldType, heldFreq, heldAmp;
    var <pending, cycles, justCommitted;

    *initClass {
        version = "Continuo";
        population = List.new;
        maxVoices = 8;
        maxSpawnPerGen = 4;
        turnover = false;
        stepDur = 1/30;
        defaultAmp = 0.3;
        // \pluck: every step gets its own envelope (the original character)
        // \tie:   an unchanged note holds, across loop boundaries too
        // \glide: the oscillator also survives frequency changes
        articulation = \tie;
        maxExpansion = 131072;
        dotChars = "~^N[=#";
        selfOps = "&!$%:";
        // Point mutation stays inside a symbol's own class, so rhythm
        // survives while pitch and timbre drift. Anything unclassified
        // (letters, punctuation) drifts toward the waveform class.
        mutClasses = ["~^N[=", "0123456789", "+-*/", "<>"];
        maxMutations = 64;
        maxGenome = 4096;

        // Narrower than the textbook 20-20000: the extremes are the first
        // thing to go with age, and small speakers do not reproduce them at
        // all. Folding into a band everyone can actually hear keeps a typo
        // audible rather than merely legal.
        minFreq = 50;
        maxFreq = 10000;
        defaultFreq = 441;
        waveChars = "~^N[";

        // The reserved symbols are pictures of their waveforms, so an
        // unrecognised character can be read as the waveform it most
        // resembles rather than flattened into noise. Round glyphs sound
        // round; pointed glyphs sound pointed; thin marks are pauses, the
        // way punctuation is a pause when reading aloud. Anything that
        // resembles nothing still falls through to noise.
        glyphMap = IdentityDictionary.new;
        "sSoOcCeuU".do    { |c| glyphMap.put(c, $~) };
        "vVwWAxXyY".do    { |c| glyphMap.put(c, $^) };
        "nMmZzKkRr".do    { |c| glyphMap.put(c, $N) };
        "]})IilLTtHhFE".do { |c| glyphMap.put(c, $[) };
        ".,'\"`".do       { |c| glyphMap.put(c, $=) };
    }

    *setup {
        var fadeTime = 0.002;
        var waves;

        // Everything P-Code makes lives in one group, so `panic` can sweep it
        // in a single message without touching anyone else's synths.
        group = Group.new(Server.default);
        // Cmd-period and s.freeAll both delete that group. These are told
        // when it happens; adding them twice is harmless.
        CmdPeriod.add(this);
        ServerTree.add(this, \default);

        waves = (
            sine:  { |freq| SinOsc.ar(freq) },
            tri:   { |freq| LFTri.ar(freq) },
            saw:   { |freq| LFSaw.ar(freq) },
            pulse: { |freq| (LFPulse.ar(freq, 0, 0.5) * 2) - 1 },
            noise: { |freq| WhiteNoise.ar }
        );

        waves.keysValuesDo { |name, ugen|
            // Plucked: the step carries its own envelope and frees itself.
            SynthDef(("pcode_" ++ name).asSymbol, { |out=0, freq=440, dur=0.0333, amp=0.3|
                var env = EnvGen.kr(
                    Env.linen(fadeTime, (dur - (fadeTime * 2)).max(0), fadeTime),
                    doneAction: 2
                );
                Out.ar(out, (ugen.value(freq) * env * amp).dup);
            }).add;

            // Held: one oscillator keeps running across steps and only
            // stops when the gate closes, so a repeated note is a single
            // unbroken tone instead of one attack every step.
            SynthDef(("pcode_" ++ name ++ "_held").asSymbol, { |out=0, freq=440, amp=0.3, gate=1|
                // The impulse holds the gate open for the first control block.
                // The server applies messages once per hardware buffer (10.7ms
                // at 512 samples), so a step shorter than that can start and
                // close a note before it has computed anything. An envelope
                // whose gate was never open has nothing to release, never
                // reaches its doneAction, and stays on the server for good.
                var env = EnvGen.kr(
                    Env.asr(fadeTime, 1, fadeTime, \lin),
                    gate + Impulse.kr(0), doneAction: 2
                );
                Out.ar(out, (ugen.value(freq) * env * Lag.kr(amp, fadeTime)).dup);
            }).add;
        };

        "P-Code % ready.".format(version).postln;
    }

    *new { |codeString|
        ^super.new.init(codeString)
    }

    // The live-coding gesture. With one voice looping this hands it the new
    // code and lets it change at its own cycle boundary, so the sound never
    // breaks. Otherwise it starts the replacement first and releases what was
    // looping after, which still avoids a gap but cannot align to a boundary
    // because layered voices have no shared one.
    //
    // One-shots take no part in the exchange. They end by themselves, and
    // code handed to one would end with it.
    *go { |codeString|
        var voice, outgoing;

        outgoing = population.select { |v| v.isLooping };
        if (outgoing.size == 1) {
            outgoing[0].swap(codeString);
            ^outgoing[0]
        };

        voice = this.new(codeString);
        if (voice.events.size == 0) {
            "go refused: '%' produces no events".format(codeString).postln;
            ^current
        };
        voice.loop;
        outgoing.do { |v| v.stop };
        ^voice
    }

    // Hands the current voice new code, taking effect at its next cycle
    // boundary. Returns false if the code produces nothing playable.
    *swap { |codeString|
        var voice;
        if (current.notNil and: { current.isLooping }) {
            ^current.swap(codeString)
        };
        voice = this.go(codeString);
        ^voice.notNil and: { voice.isLooping }
    }

    // Replaces everything immediately, cutting the sound.
    *cut { |codeString|
        this.hush;
        ^this.new(codeString).loop;
    }

    // Adds a voice alongside the ones already playing.
    *add { |codeString|
        ^this.new(codeString).loop;
    }

    *hush {
        population.copy.do { |voice| voice.stop };
        population = List.new;
        current = nil;
    }

    // Cmd-period stops the clocks, so every routine is dead after it. Forget
    // the voices too: otherwise the next go() would hand its code to a voice
    // that will never reach another cycle boundary.
    *doOnCmdPeriod { this.hush }

    // Runs whenever the server's node tree has been emptied and rebuilt. The
    // voices may still be running; they only need somewhere to play and must
    // stop believing that their old note is still sounding.
    *doOnServerTree { |server|
        group = Group.new(server);
        population.do { |voice| voice.prForgetHeld };
    }

    // Last resort when the server is already full: drops every P-Code node
    // without waiting for fades, and forgets every voice. Leaves synths that
    // belong to anything else on the server alone.
    *panic {
        population.copy.do { |voice| voice.stop };
        population = List.new;
        current = nil;
        group !? { |g| g.freeAll };
        "P-Code: all voices dropped.".postln;
    }

    *status {
        if (population.size == 0) { ^"PCode: silent".postln };
        "PCode: % voice(s), max %".format(population.size, maxVoices).postln;
        population.do { |v, i|
            "  [%] gen % | %".format(
                i.asString.padLeft(2), v.generation.asString.padLeft(4), v.source
            ).postln;
        };
    }

    // population is FIFO, so index 0 is the oldest living voice.
    *prRegister { |voice|
        if (population.includes(voice).not) { population.add(voice) };
        this.prUpdateCurrent;
    }

    *prUnregister { |voice|
        population.remove(voice);
        this.prUpdateCurrent;
    }

    // The newest loop, or a one-shot only when nothing is looping: a passing
    // one-shot should not hide the performance it was played over.
    *prUpdateCurrent {
        var loops = population.select { |v| v.isLooping };
        current = if (loops.size > 0) { loops.last } { population.last };
    }

    // Never retires `except`: a voice that stopped itself mid-generation
    // would abandon the spawn it was in the middle of.
    *prRetireOldest { |except|
        var victim = population.detect { |v| v !== except };
        victim !? { |v| v.stop };
        ^victim
    }

    init { |codeString|
        code = codeString ? "";
        source = code;
        generation = 0;
        cycles = 0;
        justCommitted = false;
        isPlaying = false;
        isLooping = false;
        hasRegex = code.find("(").notNil;
        isSelfMod = this.prHasSelfOps(code);
        verbose = isSelfMod;
        expanded = this.prExpandAll(code);
        events = this.prMergeEvents(this.prTokenize(expanded));
    }

    prHasSelfOps { |str|
        ^selfOps.any { |c| str.find(c.asString).notNil }
    }

    // ========== Expansion Pipeline ==========

    prExpandAll { |str|
        str = this.prExpandSelf(str);
        str = this.prExpandRegex(str);
        str = this.prBalanceBrackets(str);
        ^this.prExpandBrackets(str);
    }

    // ========== Self-Reference (quine) ==========

    // '&' expands to the current genome, with its own '&' stripped so
    // the recursion bottoms out at one level.
    prExpandSelf { |str|
        var result, quoted;
        if (str.find("&").isNil) { ^str };
        quoted = "";
        source.do { |c| if (c != $&) { quoted = quoted ++ c.asString } };
        result = "";
        str.do { |char|
            if (char == $&) {
                if ((result.size + quoted.size) <= maxExpansion) {
                    result = result ++ quoted;
                };
            } {
                result = result ++ char.asString;
            };
        };
        ^result;
    }

    // ========== Mutation ==========

    // Mutation ops are counted in the *expanded* string (phenotype) but
    // applied to the genome (source), so bracket nesting sets the rate.
    prMutate { |genome, phenotype|
        var nPoint = 0, nDup = 0, nDel = 0, s = genome;
        phenotype.do { |c|
            case
            { c == $! } { nPoint = nPoint + 1 }
            { c == $$ } { nDup = nDup + 1 }
            { c == $% } { nDel = nDel + 1 };
        };
        nPoint.min(maxMutations).do { s = this.prPointMutate(s) };
        nDup.min(maxMutations).do { s = this.prDuplicate(s) };
        nDel.min(maxMutations).do { s = this.prDelete(s) };
        ^s;
    }

    prPointMutate { |s|
        var out, i, ch, cls;
        if (s.size == 0) { ^s };
        i = s.size.rand;
        ch = s[i];
        // The mutation machinery is inherited, never spontaneously written:
        // without this, a stray '%' appears and deletes the whole genome.
        if (selfOps.find(ch.asString).notNil) { ^s };
        cls = mutClasses.detect { |k| k.find(ch.asString).notNil } ? mutClasses[0];
        out = s.copy;
        out.put(i, cls[cls.size.rand]);
        ^out;
    }

    prDuplicate { |s|
        var start, len, seg;
        if ((s.size == 0) or: { s.size >= maxGenome }) { ^s };
        len = rrand(1, 4).min(s.size);
        start = (s.size - len + 1).rand;
        seg = s.copyRange(start, start + len - 1);
        ^(s.keep(start + len) ++ seg ++ s.drop(start + len));
    }

    // Deletes a single symbol: duplication grows faster than deletion
    // shrinks, so lineages tend to elaborate rather than collapse.
    prDelete { |s|
        var i;
        if (s.size <= 1) { ^s };
        i = s.size.rand;
        ^(s.keep(i) ++ s.drop(i + 1));
    }

    // ========== Regex Expansion ==========

    prExpandRegex { |str|
        var result, i, depth, regexStr, pos, ast;
        result = "";
        i = 0;
        while { i < str.size } {
            if (str[i] == $() {
                depth = 1;
                i = i + 1;
                regexStr = "";
                while { (i < str.size) and: { depth > 0 } } {
                    case
                    { str[i] == $\\ } {
                        regexStr = regexStr ++ str[i].asString;
                        i = i + 1;
                        if ((i < str.size) and: { depth > 0 }) {
                            regexStr = regexStr ++ str[i].asString;
                            i = i + 1;
                        };
                    }
                    { str[i] == $( } {
                        depth = depth + 1;
                        regexStr = regexStr ++ str[i].asString;
                        i = i + 1;
                    }
                    { str[i] == $) } {
                        depth = depth - 1;
                        if (depth > 0) {
                            regexStr = regexStr ++ str[i].asString;
                        };
                        i = i + 1;
                    }
                    { true } {
                        regexStr = regexStr ++ str[i].asString;
                        i = i + 1;
                    };
                };
                ast = this.prRxParse(regexStr);
                // Every group draws from what is left of the same budget, so
                // several greedy groups in one line cannot add up past it.
                result = result ++ this.prRxGen(
                    ast, (maxExpansion - result.size).max(0)
                );
            } {
                result = result ++ str[i].asString;
                i = i + 1;
            };
        };
        ^result;
    }

    // --- Regex Parser (string -> AST) ---

    prRxParse { |str|
        var pos;
        pos = [0];
        ^this.prRxParseAlt(str, pos);
    }

    prRxParseAlt { |str, pos|
        var alts;
        alts = List.new;
        alts.add(this.prRxParseSeq(str, pos));
        while { (pos[0] < str.size) and: { str[pos[0]] == $| } } {
            pos[0] = pos[0] + 1;
            alts.add(this.prRxParseSeq(str, pos));
        };
        if (alts.size == 1) { ^alts[0] };
        ^[\alt, alts.asArray];
    }

    prRxParseSeq { |str, pos|
        var items;
        items = List.new;
        while {
            (pos[0] < str.size)
            and: { str[pos[0]] != $| }
            and: { str[pos[0]] != $) }
        } {
            items.add(this.prRxParseQuant(str, pos));
        };
        if (items.size == 0) { ^[\lit, ""] };
        if (items.size == 1) { ^items[0] };
        ^[\seq, items.asArray];
    }

    prRxParseQuant { |str, pos|
        var atom, n, m;
        atom = this.prRxParseAtom(str, pos);
        if (pos[0] < str.size) {
            case
            { str[pos[0]] == $? } {
                pos[0] = pos[0] + 1;
                ^[\rep, atom, 0, 1];
            }
            { str[pos[0]] == $* } {
                pos[0] = pos[0] + 1;
                ^[\rep, atom, 0, 16];
            }
            { str[pos[0]] == $+ } {
                pos[0] = pos[0] + 1;
                ^[\rep, atom, 1, 16];
            }
            { str[pos[0]] == ${ } {
                pos[0] = pos[0] + 1;
                n = this.prRxParseInt(str, pos);
                if ((pos[0] < str.size) and: { str[pos[0]] == $, }) {
                    pos[0] = pos[0] + 1;
                    m = this.prRxParseInt(str, pos);
                } {
                    m = n;
                };
                if ((pos[0] < str.size) and: { str[pos[0]] == $} }) {
                    pos[0] = pos[0] + 1;
                };
                ^[\rep, atom, n, m.min(1024)];
            };
        };
        ^atom;
    }

    prRxParseAtom { |str, pos|
        var char, chars, result, from, to;
        if (pos[0] >= str.size) { ^[\lit, ""] };
        char = str[pos[0]];

        case
        { char == $[ } {
            // Character class [abc] or [a-z]
            pos[0] = pos[0] + 1;
            chars = List.new;
            while { (pos[0] < str.size) and: { str[pos[0]] != $] } } {
                char = str[pos[0]];
                if (char == $\\) {
                    pos[0] = pos[0] + 1;
                    if (pos[0] < str.size) {
                        if (str[pos[0]] == $d) {
                            "0123456789".do { |c| chars.add(c) };
                        } {
                            chars.add(str[pos[0]]);
                        };
                        pos[0] = pos[0] + 1;
                    };
                } {
                    if (((pos[0] + 2) < str.size)
                        and: { str[pos[0] + 1] == $- }
                        and: { str[pos[0] + 2] != $] }
                    ) {
                        from = str[pos[0]].ascii;
                        to = str[pos[0] + 2].ascii;
                        if (from > to) {
                            { var tmp; tmp = from; from = to; to = tmp }.value;
                        };
                        while { from <= to } {
                            chars.add(from.asAscii);
                            from = from + 1;
                        };
                        pos[0] = pos[0] + 3;
                    } {
                        chars.add(char);
                        pos[0] = pos[0] + 1;
                    };
                };
            };
            if ((pos[0] < str.size) and: { str[pos[0]] == $] }) {
                pos[0] = pos[0] + 1;
            };
            ^[\class, chars.asArray];
        }
        { char == $( } {
            // Nested group
            pos[0] = pos[0] + 1;
            result = this.prRxParseAlt(str, pos);
            if ((pos[0] < str.size) and: { str[pos[0]] == $) }) {
                pos[0] = pos[0] + 1;
            };
            ^result;
        }
        { char == $. } {
            // Any P-Code symbol
            pos[0] = pos[0] + 1;
            ^[\dot];
        }
        { char == $\\ } {
            // Escape sequence
            pos[0] = pos[0] + 1;
            if (pos[0] < str.size) {
                char = str[pos[0]];
                pos[0] = pos[0] + 1;
                if (char == $d) {
                    ^[\class, "0123456789".as(Array)];
                };
                ^[\lit, char.asString];
            };
            ^[\lit, ""];
        }
        { true } {
            // Literal character
            pos[0] = pos[0] + 1;
            ^[\lit, char.asString];
        };
    }

    prRxParseInt { |str, pos|
        var numStr;
        numStr = "";
        while { (pos[0] < str.size) and: { str[pos[0]].isDecDigit } } {
            numStr = numStr ++ str[pos[0]].asString;
            pos[0] = pos[0] + 1;
        };
        ^if (numStr.size > 0) { numStr.asInteger } { 0 };
    }

    // --- Regex Generator (AST -> random string) ---

    // Emits into a shared buffer under the same budget the other expanders
    // use. Nested quantifiers multiply — ((.{1024}){1024}){1024} is a billion
    // characters — so the cap has to be checked inside the repeat loop, not
    // only on the result.
    prRxGen { |node, room|
        var out = List.new;
        this.prRxEmit(node, out, room ? maxExpansion);
        ^out.as(String)
    }

    prRxEmit { |node, out, room|
        var type, count;
        if (node.isNil) { ^this };
        if (out.size >= room) { ^this };
        type = node[0];
        case
        { type == \lit } {
            node[1].do { |c| if (out.size < room) { out.add(c) } };
        }
        { type == \dot } { out.add(dotChars[dotChars.size.rand]) }
        { type == \class } {
            if (node[1].size > 0) { out.add(node[1][node[1].size.rand]) };
        }
        { type == \alt } {
            this.prRxEmit(node[1][node[1].size.rand], out, room);
        }
        { type == \seq } {
            node[1].do { |item| this.prRxEmit(item, out, room) };
        }
        { type == \rep } {
            count = rrand(node[2], node[3]);
            count.do {
                if (out.size < room) { this.prRxEmit(node[1], out, room) };
            };
        };
        ^this
    }

    // ========== Bracket Expansion ==========

    prExpandBrackets { |str|
        var stack, inner;
        stack = List.new;
        stack.add("");

        str.do { |char|
            case
            { char == $< } {
                stack.add("");
            }
            { char == $> } {
                if (stack.size > 1) {
                    inner = stack.pop;
                    if ((stack.last.size + (inner.size * 2)) > maxExpansion) {
                        stack.put(stack.size - 1, stack.last ++ inner);
                    } {
                        stack.put(stack.size - 1, stack.last ++ inner ++ inner);
                    };
                };
            }
            {
                stack.put(stack.size - 1, stack.last ++ char.asString);
            };
        };

        // Auto-complete unclosed brackets
        while { stack.size > 1 } {
            inner = stack.pop;
            if ((stack.last.size + (inner.size * 2)) > maxExpansion) {
                stack.put(stack.size - 1, stack.last ++ inner);
            } {
                stack.put(stack.size - 1, stack.last ++ inner ++ inner);
            };
        };

        ^stack[0];
    }

    // ========== Merge Consecutive Events ==========

    // Raw events are [type, freq, stepDur, amp]; runs that agree on all four
    // collapse into one [type, freq, totalDur, amp] so a held note is a single
    // synth instead of a string of separately-enveloped clicks.
    prMergeEvents { |rawEvents|
        var result, type, freq, step, amp, artic, total;
        if (rawEvents.size == 0) { ^rawEvents };
        result = List.new;
        type  = rawEvents[0][0];
        freq  = rawEvents[0][1];
        step  = rawEvents[0][2];
        amp   = rawEvents[0][3];
        artic = rawEvents[0][4];
        total = step;
        rawEvents.do { |e, i|
            if (i > 0) {
                if ((e[0] == type) and: { e[1] == freq }
                    and: { e[2] == step } and: { e[3] == amp }
                    and: { e[4] == artic })
                {
                    total = total + e[2];
                } {
                    result.add([type, freq, total, amp, artic]);
                    type = e[0]; freq = e[1]; step = e[2];
                    amp = e[3]; artic = e[4];
                    total = step;
                };
            };
        };
        result.add([type, freq, total, amp, artic]);
        ^result.asArray;
    }

    // ========== Recovery ==========

    // Folds a frequency into the audible band by octaves instead of clipping
    // it. A digit typed twice moves the note an octave, not out of hearing,
    // and the pitch class survives. Returns nil when there is no pitch to
    // recover at all, so the caller can fall back to the last one heard.
    prFold { |f|
        var n = 0;
        if (f.isNil) { ^nil };
        if (f != f) { ^nil };            // NaN
        f = f.abs;
        if (f <= 0) { ^nil };
        while { (f < minFreq) and: { n < 64 } } { f = f * 2; n = n + 1 };
        while { (f > maxFreq) and: { n < 64 } } { f = f * 0.5; n = n + 1 };
        if ((f < minFreq) or: { f > maxFreq }) { ^nil };
        ^f
    }

    prApplyOp { |oper, freq, num|
        case
        { oper == $+ } { ^freq + num }
        { oper == $- } { ^freq - num }
        { oper == $* } { ^freq * num }
        { oper == $/ } { if (num != 0) { ^freq / num } { ^freq } };
        ^freq
    }

    // An unopened '>' gets its '<' at the head of the code, mirroring the
    // way an unclosed '<' already gets its '>' at the end. Brackets are
    // balanced from whichever side is missing.
    prBalanceBrackets { |str|
        var depth = 0, deficit = 0;
        str.do { |c|
            case
            { c == $< } { depth = depth + 1 }
            { c == $> } { if (depth > 0) { depth = depth - 1 } { deficit = deficit + 1 } };
        };
        if (deficit == 0) { ^str };
        ^(String.fill(deficit, { $< }) ++ str);
    }

    // ========== Tokenizer ==========

    prTokenize { |str|
        var result, i, freq, op, char, numStr, num, hasDot;
        var dur, amp, rebind, sym;
        var lastNum, lastFreq, heard, artic, prevFreq;
        result = List.new;
        i = 0;
        freq = 0;
        op = nil;
        lastNum = 0;
        // What the register held before the most recent number. '_' and ';'
        // read the register but must not consume it, so they put this back.
        prevFreq = 0;
        // The pitch last actually heard. Code that asks for a waveform
        // without a usable frequency gets this instead of silence.
        lastFreq = defaultFreq;
        // Interpreter state. Rebuilt from the class defaults at the start of
        // every generation, then rewritten by the code as it runs, so the
        // sound of a genome depends on nothing but the genome.
        dur = stepDur;
        amp = defaultAmp;
        artic = articulation;
        rebind = IdentityDictionary.new;

        while { i < str.size } {
            char = str[i];

            if (char.isDecDigit) {
                numStr = "";
                hasDot = false;
                while { (i < str.size) and: {
                    str[i].isDecDigit or: { (str[i] == $.) and: { hasDot.not } }
                } } {
                    if (str[i] == $.) { hasDot = true };
                    numStr = numStr ++ str[i].asString;
                    i = i + 1;
                };
                num = numStr.asFloat;
                lastNum = num;
                prevFreq = freq;

                if (op.notNil) {
                    freq = this.prApplyOp(op, freq, num);
                    op = nil;
                } {
                    freq = num;
                };
            } {
                case
                { char == $? } {
                    // ?XY rebinds symbol X to behave as Y for the rest of
                    // this generation. Consumes its two operands.
                    if ((i + 2) < str.size) { rebind.put(str[i+1], str[i+2]) };
                    i = i + 3;
                }
                { char == $| } {
                    // |p |t |g pick how notes join, overriding the class
                    // setting for the rest of this generation.
                    if ((i + 1) < str.size) {
                        case
                        { str[i+1] == $p } { artic = \pluck }
                        { str[i+1] == $t } { artic = \tie }
                        { str[i+1] == $g } { artic = \glide };
                    };
                    i = i + 2;
                }
                { true } {
                    // Explicit rebinding first, then glyph reading, so a
                    // rebinding target is understood the same way as any
                    // other character: '?~s' means sine, not noise.
                    sym = rebind[char] ? char;
                    sym = glyphMap[sym] ? sym;

                    if (waveChars.find(sym.asString).notNil) {
                        // An operator that never got its operand reuses the
                        // most recent number, rather than dropping the intent.
                        if (op.notNil) {
                            freq = this.prApplyOp(op, freq, lastNum);
                            op = nil;
                        };
                        heard = this.prFold(freq);
                        if (heard.isNil) { heard = lastFreq } { lastFreq = heard };
                    };

                    case
                    { sym == $~ } { result.add([\sine, heard, dur, amp, artic]) }
                    { sym == $^ } { result.add([\tri, heard, dur, amp, artic]) }
                    { sym == $N } { result.add([\saw, heard, dur, amp, artic]) }
                    { sym == $[ } { result.add([\pulse, heard, dur, amp, artic]) }
                    { sym == $= } { result.add([\rest, 0, dur, amp, artic]) }
                    // These read the shared register and hand it back. A
                    // directive should cost a tempo or a level, never the
                    // pitch that was already there.
                    { sym == $_ } { dur = 1 / freq.clip(0.5, 500); freq = prevFreq }
                    { sym == $; } { amp = freq.clip(0, 1); freq = prevFreq }
                    { sym == $+ } { op = $+ }
                    { sym == $- } { op = $- }
                    { sym == $* } { op = $* }
                    { sym == $/ } { op = $/ }
                    { sym.isSpace } { /* skip whitespace */ }
                    { true } { result.add([\noise, 0, dur, amp, artic]) };
                    i = i + 1;
                };
            };
        };

        ^result.asArray;
    }

    // ========== Playback ==========

    play {
        this.stop;
        isPlaying = true;
        isLooping = false;
        PCode.prRegister(this);
        routine = Routine({
            this.prPlayGeneration;
            // Only true if swap() handed this voice new code meanwhile.
            while { this.isLooping } { this.prPlayGeneration };
            this.stop;
        }).play;
        ^this
    }

    loop {
        this.stop;
        isPlaying = true;
        isLooping = true;
        PCode.prRegister(this);
        routine = Routine({
            while { this.isLooping } {
                this.prPlayGeneration;
            };
        }).play;
        ^this
    }

    prPlayGeneration {
        var phenotype;

        // The cycle boundary: new code takes over here, between generations,
        // so a pattern is never cut in half.
        pending !? { |prepared| this.prAdopt(prepared); pending = nil };

        if (justCommitted) {
            // Play exactly what was prepared off the critical path. Without
            // this, regex and self-modifying code would be re-expanded and
            // re-tokenized right here, which is the work the swap was meant
            // to have done in advance.
            justCommitted = false;
            phenotype = expanded;
        } {
            if (hasRegex or: { isSelfMod }) {
                phenotype = this.prExpandAll(source);
                expanded = phenotype;
                events = this.prMergeEvents(this.prTokenize(phenotype));
            } {
                phenotype = expanded;
            };
        };

        this.prPlayEvents(events);

        if (isSelfMod) {
            var nSpawn = 0, before = source;
            phenotype.do { |c| if (c == $:) { nSpawn = nSpawn + 1 } };

            source = this.prMutate(source, phenotype);
            generation = generation + 1;
            // A mutation can destroy the mutator itself: the lineage ends.
            isSelfMod = this.prHasSelfOps(source);
            hasRegex = source.find("(").notNil;
            // Only drift is worth reporting; a stable genome would otherwise
            // print an identical line 30 times a second.
            if (verbose and: { source != before }) {
                "gen % | %".format(generation, source).postln;
                if (isSelfMod.not) { "  (mutator lost - genome is now fixed)".postln };
            };

            nSpawn.min(maxSpawnPerGen).do { this.prSpawn };
        };

        // Counts what this voice has actually played, across code changes.
        // Never reset on adoption: once a voice has sounded, later swaps must
        // keep waiting for a boundary.
        cycles = cycles + 1;
    }

    // ========== Hot swap ==========

    // Hands a running voice new code without breaking the sound. The new code
    // is fully expanded and tokenized here, while the old one is still
    // playing; only if that yields something playable is it queued. The
    // exchange itself happens at the next cycle boundary, and the old note is
    // released after the new one is already sounding.
    //
    // Returns false and keeps the current performance untouched if the new
    // code produces no events at all — the one thing this language treats as
    // unplayable.
    swap { |newCode|
        var prepared = PCode(newCode);
        if (prepared.events.size == 0) {
            if (verbose) {
                "swap refused: '%' produces no events".format(newCode).postln;
            };
            ^false
        };
        // A one-shot would stop before reaching the new code, so it goes on
        // as a loop.
        if (isPlaying) { isLooping = true; PCode.prUpdateCurrent };
        // A voice that has not sounded yet has no boundary to wait for, and
        // queueing here would leave `code` describing something that is never
        // going to play. Two go() calls in a row should simply mean the second
        // one, so take it now.
        if (cycles == 0) { this.prAdopt(prepared); ^true };
        pending = prepared;
        ^true
    }

    // Called at the top of a generation, never mid-pattern.
    prAdopt { |prepared|
        code      = prepared.code;
        source    = prepared.source;
        expanded  = prepared.expanded;
        events    = prepared.events;
        hasRegex  = prepared.hasRegex;
        isSelfMod = prepared.isSelfMod;
        // A different genome is a different lineage, so the count starts over.
        generation = 0;
        // The phenotype was built while the old code was still playing, so
        // the next cycle can use it as-is. The boundary commits; it does not
        // compute. Regeneration resumes on the cycle after that.
        justCommitted = true;
        if (verbose) { "swap -> %".format(code).postln };
    }

    // Replication is imperfect: the child carries one copying error, so a
    // genome needs nothing but ':' to found a diverging population.
    prSpawn {
        var child;
        if (PCode.population.size >= PCode.maxVoices) {
            // At carrying capacity. By default the birth simply fails, so the
            // population settles and stays listenable; with turnover on, the
            // oldest voice makes room and lineages churn indefinitely.
            if (PCode.turnover.not) { ^nil };
            if (PCode.prRetireOldest(this).isNil) { ^nil };
        };
        child = PCode(this.prPointMutate(source));
        child.verbose = false;   // a population would flood the post window
        ^child.loop;
    }

    prPlayEvents { |currentEvents|
        if (currentEvents.size > 0) {
            currentEvents.do { |event|
                this.prSound(event[0], event[1], event[2], event[3], event[4]);
                event[2].wait;
            };
        } {
            stepDur.wait;
        };
    }

    // Frequencies arrive already folded into the audible band by the tokenizer.
    prSound { |type, freq, dur, amp, artic|
        var unchanged, previous;

        // A stopped voice makes no sound: a note started after stop() would
        // have nobody left to close its gate.
        if (isPlaying.not) { ^this };

        if (type == \rest) { ^this.prRelease };

        if (artic == \pluck) {
            this.prRelease;
            ^Synth(("pcode_" ++ type).asSymbol,
                [\freq, freq, \dur, dur, \amp, amp], PCode.group);
        };

        // Nothing about the note changed, so let the oscillator keep running.
        // This is what carries a tone across the end of a generation.
        unchanged = heldSynth.notNil and: { heldType == type } and: {
            (artic == \glide) or: { heldFreq == freq }
        };

        if (unchanged) {
            if (freq != heldFreq) { heldSynth.set(\freq, freq); heldFreq = freq };
            if (amp != heldAmp) { heldSynth.set(\amp, amp); heldAmp = amp };
            ^this
        };

        // Start the replacement first and release the outgoing note after, so
        // the two fades overlap instead of meeting at silence. This is what
        // carries the sound across a code swap as well as a note change.
        previous = heldSynth;
        heldSynth = Synth(("pcode_" ++ type ++ "_held").asSymbol,
            [\freq, freq, \amp, amp], PCode.group);
        heldType = type;
        heldFreq = freq;
        heldAmp = amp;
        previous !? { |syn| syn.set(\gate, 0) };
        ^this
    }

    prRelease {
        heldSynth !? { |syn| syn.set(\gate, 0) };
        ^this.prForgetHeld
    }

    prForgetHeld {
        heldSynth = nil;
        heldType = nil;
        ^this
    }

    stop {
        var r = routine;
        isLooping = false;
        isPlaying = false;
        routine = nil;
        this.prRelease;
        PCode.prUnregister(this);
        // Stopping the running routine from inside itself never returns,
        // so every bit of bookkeeping has to happen before this line.
        r !? { r.stop };
        ^this
    }

    // Rewind the lineage back to the original code.
    reset {
        source = code;
        generation = 0;
        hasRegex = code.find("(").notNil;
        isSelfMod = this.prHasSelfOps(code);
        expanded = this.prExpandAll(code);
        events = this.prMergeEvents(this.prTokenize(expanded));
        ^this
    }

    // ========== Debug ==========

    dump {
        var maxShow = 20, totalDur;
        totalDur = events.collect({ |e| e[2] }).sum;
        "PCode: '%'".format(code).postln;
        if (source != code) {
            "Genome: '%' (gen %)".format(source, generation).postln;
        };
        if (hasRegex) { "Regex: enabled (re-expanded each loop)".postln };
        if (isSelfMod) { "Self-mod: enabled (genome mutates each loop)".postln };
        "Expanded: % chars (example)".format(expanded.size).postln;
        "Events: %".format(events.size).postln;
        "Duration: ~% sec".format(totalDur.round(0.001)).postln;
        events.keep(maxShow).do { |e, i|
            "  [%] % %Hz %s amp % %".format(
                i, e[0], e[1].round(0.01), e[2].round(0.001), e[3].round(0.01), e[4]
            ).postln
        };
        if (events.size > maxShow) {
            "  ... (% more)".format(events.size - maxShow).postln;
        };
    }

    printOn { |stream|
        stream << "PCode('" << source << "', " << events.size << " events, "
        << events.collect({ |e| e[2] }).sum.round(0.001) << "sec"
        << if(hasRegex) { ", regex" } { "" }
        << if(isSelfMod) { ", gen " ++ generation } { "" } << ")";
    }
}
