PCode {
    classvar <current;
    classvar <>stepDur;
    classvar <>defaultAmp;
    classvar maxExpansion;
    classvar dotChars;

    var <code, <expanded, <events;
    var routine, <isPlaying, <isLooping;
    var <hasRegex;

    *initClass {
        stepDur = 1/30;
        defaultAmp = 0.3;
        maxExpansion = 131072;
        dotChars = "~^N[=#";
    }

    *setup {
        var fadeTime = 0.002;

        SynthDef(\pcode_sine, { |out=0, freq=440, dur=0.0333, amp=0.3|
            var sig = SinOsc.ar(freq);
            var env = EnvGen.kr(
                Env.linen(fadeTime, (dur - (fadeTime * 2)).max(0), fadeTime),
                doneAction: 2
            );
            Out.ar(out, (sig * env * amp).dup);
        }).add;

        SynthDef(\pcode_tri, { |out=0, freq=440, dur=0.0333, amp=0.3|
            var sig = LFTri.ar(freq);
            var env = EnvGen.kr(
                Env.linen(fadeTime, (dur - (fadeTime * 2)).max(0), fadeTime),
                doneAction: 2
            );
            Out.ar(out, (sig * env * amp).dup);
        }).add;

        SynthDef(\pcode_saw, { |out=0, freq=440, dur=0.0333, amp=0.3|
            var sig = LFSaw.ar(freq);
            var env = EnvGen.kr(
                Env.linen(fadeTime, (dur - (fadeTime * 2)).max(0), fadeTime),
                doneAction: 2
            );
            Out.ar(out, (sig * env * amp).dup);
        }).add;

        SynthDef(\pcode_pulse, { |out=0, freq=440, dur=0.0333, amp=0.3|
            var sig = LFPulse.ar(freq, 0, 0.5) * 2 - 1;
            var env = EnvGen.kr(
                Env.linen(fadeTime, (dur - (fadeTime * 2)).max(0), fadeTime),
                doneAction: 2
            );
            Out.ar(out, (sig * env * amp).dup);
        }).add;

        SynthDef(\pcode_noise, { |out=0, dur=0.0333, amp=0.3|
            var sig = WhiteNoise.ar;
            var env = EnvGen.kr(
                Env.linen(fadeTime, (dur - (fadeTime * 2)).max(0), fadeTime),
                doneAction: 2
            );
            Out.ar(out, (sig * env * amp).dup);
        }).add;

        "PCode ready.".postln;
    }

    *new { |codeString|
        ^super.new.init(codeString)
    }

    *go { |codeString|
        current !? { current.stop };
        current = this.new(codeString).loop;
        ^current
    }

    *hush {
        current !? { current.stop };
        current = nil;
    }

    init { |codeString|
        code = codeString ? "";
        isPlaying = false;
        isLooping = false;
        hasRegex = code.find("(").notNil;
        expanded = this.prExpandAll(code);
        events = this.prMergeEvents(this.prTokenize(expanded));
    }

    // ========== Expansion Pipeline ==========

    prExpandAll { |str|
        str = this.prExpandRegex(str);
        ^this.prExpandBrackets(str);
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
                result = result ++ this.prRxGen(ast);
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

    prRxGen { |node|
        var type, count, result;
        if (node.isNil) { ^"" };
        type = node[0];
        case
        { type == \lit } { ^node[1] }
        { type == \dot } { ^dotChars[dotChars.size.rand].asString }
        { type == \class } {
            if (node[1].size > 0) {
                ^node[1][node[1].size.rand].asString;
            };
            ^"";
        }
        { type == \alt } {
            ^this.prRxGen(node[1][node[1].size.rand]);
        }
        { type == \seq } {
            result = "";
            node[1].do { |item| result = result ++ this.prRxGen(item) };
            ^result;
        }
        { type == \rep } {
            count = rrand(node[2], node[3]);
            result = "";
            count.do { result = result ++ this.prRxGen(node[1]) };
            ^result;
        };
        ^"";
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

    prMergeEvents { |rawEvents|
        var result, prev;
        if (rawEvents.size == 0) { ^rawEvents };
        result = List.new;
        prev = [rawEvents[0][0], rawEvents[0][1], 1];
        rawEvents.do { |event, i|
            if (i > 0) {
                if ((event[0] == prev[0]) and: { event[1] == prev[1] }) {
                    prev[2] = prev[2] + 1;
                } {
                    result.add(prev.copy);
                    prev = [event[0], event[1], 1];
                };
            };
        };
        result.add(prev);
        ^result.asArray;
    }

    // ========== Tokenizer ==========

    prTokenize { |str|
        var result, i, freq, op, char, numStr, num, hasDot;
        result = List.new;
        i = 0;
        freq = 0;
        op = nil;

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

                if (op.notNil) {
                    case
                    { op == $+ } { freq = freq + num }
                    { op == $- } { freq = freq - num }
                    { op == $* } { freq = freq * num }
                    { op == $/ } { if (num != 0) { freq = freq / num } };
                    op = nil;
                } {
                    freq = num;
                };
            } {
                case
                { char == $~ } { result.add([\sine, freq]) }
                { char == $^ } { result.add([\tri, freq]) }
                { char == $N } { result.add([\saw, freq]) }
                { char == $[ } { result.add([\pulse, freq]) }
                { char == $= } { result.add([\rest, 0]) }
                { char == $+ } { op = $+ }
                { char == $- } { op = $- }
                { char == $* } { op = $* }
                { char == $/ } { op = $/ }
                { char.isSpace } { /* skip whitespace */ }
                { true } { result.add([\noise, 0]) };
                i = i + 1;
            };
        };

        ^result.asArray;
    }

    // ========== Playback ==========

    play {
        this.stop;
        isPlaying = true;
        isLooping = false;
        routine = Routine({
            this.prPlayEvents;
        }).play;
        ^this
    }

    loop {
        this.stop;
        isPlaying = true;
        isLooping = true;
        routine = Routine({
            while { this.isLooping } {
                this.prPlayEvents;
            };
        }).play;
        ^this
    }

    prPlayEvents {
        var currentEvents;
        if (hasRegex) {
            currentEvents = this.prMergeEvents(
                this.prTokenize(this.prExpandAll(code))
            );
        } {
            currentEvents = events;
        };
        if (currentEvents.size > 0) {
            currentEvents.do { |event|
                var type, freq, count, dur;
                type = event[0];
                freq = event[1];
                count = event[2] ? 1;
                dur = stepDur * count;

                case
                { type == \rest } { /* silence */ }
                { type == \noise } {
                    Synth(\pcode_noise, [\dur, dur, \amp, defaultAmp]);
                }
                { true } {
                    Synth(("pcode_" ++ type).asSymbol, [
                        \freq, freq.abs.max(0.01),
                        \dur, dur,
                        \amp, defaultAmp
                    ]);
                };

                dur.wait;
            };
        } {
            stepDur.wait;
        };
    }

    stop {
        isLooping = false;
        isPlaying = false;
        routine !? { routine.stop };
        routine = nil;
        ^this
    }

    // ========== Debug ==========

    dump {
        var maxShow = 20, totalSteps;
        totalSteps = events.collect({ |e| e[2] ? 1 }).sum;
        "PCode: '%'".format(code).postln;
        if (hasRegex) { "Regex: enabled (re-expanded each loop)".postln };
        "Expanded: % chars (example)".format(expanded.size).postln;
        "Events: % (% steps merged)".format(totalSteps, events.size).postln;
        "Duration: ~% sec".format((totalSteps * stepDur).round(0.001)).postln;
        events.keep(maxShow).do { |e, i|
            "  [%] % %Hz x%".format(i, e[0], e[1].round(0.01), e[2] ? 1).postln
        };
        if (events.size > maxShow) {
            "  ... (% more)".format(events.size - maxShow).postln;
        };
    }

    printOn { |stream|
        stream << "PCode('" << code << "', " << events.size << " events, "
        << (events.size * stepDur).round(0.001) << "sec"
        << if(hasRegex) { ", regex" } { "" } << ")";
    }
}
