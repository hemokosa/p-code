## Language specification

**P-Code Continuo** — named for the basso continuo, the part that plays from the first bar to the last without stopping. Being error-free was P-Code's founding idea; what this version adds is that it does not fall silent either. The SuperCollider class is still `PCode`.

P-Code is a language for live coding that evolved from the idea of describing rhythm machine patterns in text form and incorporated elements of programming. The code is interpreted from left to right, divided into numbers and other symbols, and executed. All numbers are processed as frequencies.

Nothing is an error, and nothing falls silent: a symbol that cannot be interpreted is read as the waveform its glyph resembles, and only a glyph resembling nothing becomes white noise. See **Error Recovery** for the rest of the recovery rules.

| Symbol | Meaning |
| - | - |
| ~ | Sign Wave  |
| ^ | Trianglar Wave |
| N | Sawtooth Wave |
| [ | Square Wave |
| = | Mute (Rest) |
| \<CODE\> | Iterate `CODE` |
| NUMBER | Set frequency (Hz) |
| +NUMBER | Adding `NUMBER` to set frequency |
| -NUMBER | Substructing `NUMBER` to set frequency |
| *NUMBER | Multiply `NUMBER` to set frequency |
| /NUMBER | Devide `NUMBER` to set frequency |
| (REGEX) | Generate random string from regular expression |
| & | Self-quote: insert the running genome here |
| ! | Point mutation |
| $ | Duplication |
| % | Deletion |
| : | Replicate: spawn a mutated copy as a new voice |
| _ | Set steps per second from the register |
| ; | Set amplitude from the register |
| ?XY | Rebind symbol `X` to behave as symbol `Y` |
| \|X | Choose how notes join: `p` pluck, `t` tie, `g` glide |

## Tutorial

### Numbers and Symbols

The number means the frequency. One symbol becomes a unit of time (1/30 sec).

Sine wave at 441Hz.
```
441~
```

A square wave. 11025 Hz is above the audible ceiling, so it folds down to 5512.5 Hz.
```
11025[
```

Decimals can also be used for numbers.

Triangular wave at 123.456Hz.
```
123.456^
```

To keep playing the same sound, make the same symbols in succession.

Sawtooth wave duration of 882Hz (0.5 seconds).
```
882NNNNNNNNNNNNNNNNNNN
```

### Repeat
The same thing can be written over and over again. Repeat the part sandwiched by `< >`.

2^ (number of nests) repeated in the nest of `< >`.
```
882N
882<N>
882<<N>>
882<<<N>>>
882<<<<N>>>>
```

In this way, the length of the sound doubles. Also, if parentheses are missing, they are completed at the end.
```
882<<<<N>
```

All but unreserved characters (symbols) are interpreted as white noise.

Intermittent noise (repetition of noise and mute (rest))
```
<<<<#=>>>>
```

### Arithmetic

The frequency can be used to calculate the addition and division.

1550Hz square wave
```
44100/7/5/2/3*5+1000-500[[[[
```

A number without an operation symbol is considered to be an absolute value.

Intermittent repetition of 441Hz and 882Hz sine waves
```
<<<<441~~==+441~~==>>>
```

The above code can also be written as follows.

```
882<<<-441~~==+441~~==>>>
```
```
<<<<441~~==*2~~==>>>
```

I can use repetition to create different rhythms.

```
<<<<441~~==*2~~==>>>
```

The frequency can also be continuously changed.

Sine wave sweep (linear)
```
100<<<<<<<<<+10~>>>>>>
```

Inverse sweep of sine wave (linear)
```
10000<<<<<<<<<<10~>>>>>>
```

Sweep of sine wave (logarithmic)
```
20<<<<<<<*1.1~~>>>>
```

Inverse sweep of the sine wave (logarithmic)
```
20000<<<<<<</1.1.1~~>>>
```

### Swapping Code While It Plays

Evaluating `PCode.go` during a performance exchanges the code without breaking the sound:

```
the old code keeps playing
  → the new code is fully expanded and tokenized
  → if it is playable, it takes over at the next cycle boundary
  → the outgoing note is released after the new one is already sounding
```

Expansion and tokenization happen before the switch, so nothing is computed on the boundary itself. The boundary commits and nothing more: the prepared phenotype is played as-is for one cycle, and regex or self-modifying code resumes regenerating from the cycle after that. A pattern is never cut in half. Measured on a 2.00 second cycle, the pitch changes 1.98 seconds in — at the boundary, not at the moment of the request.

The cost lands where the old code is still covering it. Swapping into `441((.{500}){500})` spends 848 ms inside `swap`, and none at the boundary.

Code that produces no events at all is refused and the performance continues untouched. That is the only state this language treats as unplayable.

```supercollider
PCode.go("441~");
PCode.go("?~N");     // directives only, no events -> refused, 441~ keeps playing
PCode.cut("882N");   // replaces immediately, without waiting for a boundary
```

| Method | Behaviour |
| - | - |
| `PCode.go(code)` | Takes over at the next cycle boundary; starts if nothing is playing |
| `PCode.swap(code)` | Same, and returns whether the swap was accepted |
| `PCode.cut(code)` | Replaces immediately |
| `PCode.add(code)` | Layers a voice without stopping anything |
| `PCode.hush` | Stops everything |

### Articulation

A step is 1/30 second, so a repeated note like `441~` is a new event every step. Whether those events are one continuous tone or a string of separate attacks is a setting.

| `PCode.articulation` | Behaviour |
| - | - |
| `\tie` (default) | The oscillator keeps running while the note is unchanged, across loop boundaries too |
| `\glide` | It also survives frequency changes, so sweeps glide |
| `\pluck` | Every step gets its own envelope — the original character |

Under `\pluck` each step fades to zero and back, which measures as 91 amplitude drops to exact zero over 1.2 seconds of `441~`. Under `\tie` the same measurement finds none.

Notes are separated with the rest symbol `=`. `441~~==441~~` is two notes under any setting; `441~882~` is two attacks under `\tie` and one gliding tone under `\glide`.

The same choice can be written in the code itself with `|p`, `|t`, or `|g`, overriding the class setting for the rest of the generation, exactly as `_` and `;` do for tempo and amplitude.

```
|p441~              plucked, whatever the class setting is
|g200<<<<<+10~>>>>  a glided sweep in this voice only
441~~|p441~~|g441~~ tie, then pluck, then glide
```

Whitespace after the directive is ignored, so `|p 441~` and `|p441~` are the same. An operand that is not `p`, `t`, or `g` is ignored rather than being an error. Like the other machinery, `|` can be lost to mutation but is never created by it.

Inside a regex `|` is alternation, and is consumed there before the tokenizer sees it, so `(441|882)~` is unaffected.

### Error Recovery

P-Code has no errors. That alone is not enough: **if a mistake produces silence, the performance still stops.**

These ordinary typos all used to fall silent.

```
~~~~          forgot the frequency        -> 0 Hz
0~~~~         typed the frequency as 0    -> 0 Hz
4410000~~     one zero too many           -> above hearing
0.5~~         decimal point slipped       -> below hearing
441~0.5;~~    ';' ate the frequency       -> 0.5 Hz
441-441~~     arithmetic landed on zero   -> 0 Hz
```

So "replace what cannot be read with noise" became "infer what was meant from what is nearby". Six mechanisms do this.

**1. Octave folding.** A frequency outside the audible band is folded into it by octaves rather than clipped, so a mistyped digit moves the note an octave instead of out of hearing. The pitch class survives. Only the sounding pitch is folded — the register keeps its exact value, so arithmetic stays exact. A side effect: sweeps no longer run out of hearing, they wrap and rise forever.

**2. Frequency memory.** A waveform reached with no usable frequency uses the last pitch actually heard, or `defaultFreq` (441 Hz) if nothing has sounded yet. `2_~~~~` sounds at 441 Hz rather than folding the tempo operand into a pitch.

**3. Glyph reading.** An unreserved character is read as the waveform it resembles. The reserved symbols are already pictures of their waveforms, so this is consistent rather than arbitrary.

| Glyph | Read as |
| - | - |
| round: `s S o O c C e u U` | `~` sine |
| pointed: `v V w W A x X y Y` | `^` triangle |
| diagonal: `n M m Z z K k R r` | `N` sawtooth |
| straight, cornered: `] } ) \| I i l L T t H h F E` | `[` square |
| small marks: `. , ' " ` ` | `=` rest |
| resembling nothing: `# @ d g b q` | noise |

Punctuation becomes a rest, the way it becomes a pause when reading aloud. `Hello, world!` is now a melody rather than a burst of noise. Noise remains for characters that resemble nothing, so `#` and `@` still sound exactly as before.

**4. Brackets balance from both sides.** An unclosed `<` has always been closed at the end; now an unopened `>` is opened at the head.

```
441<~=     ->  441~=~=
441~=>     ->  441~=441~=
```

**5. Dangling operators.** An operator that reaches a waveform without its operand reuses the most recent number: `441+~` is 882 Hz.

**6. Non-consuming directives.** `_` and `;` read the shared register and put back what was there, so setting a tempo or a level never costs the pitch already in hand. `441~0.5;~~` sounds 441 Hz twice, the second at amplitude 0.5.

The band defaults to **50–10000 Hz**, deliberately inside the textbook 20–20000. The extremes are the first thing to go with age and small speakers do not reproduce them at all, so folding into a band everyone can actually hear serves the goal better. Under this default `11025[` sounds at 5512.5 Hz.

```supercollider
PCode.minFreq = 50;
PCode.maxFreq = 10000;
PCode.defaultFreq = 441;
```

The band is a live parameter, so folding can be narrowed into a register. Keep the ceiling at least twice the floor: a band under an octave wide has pitches with no representative in it, and those fall back to the remembered frequency instead of folding.

### Regex (Regular Expression)

By wrapping a regular expression in `( )`, you can generate random P-Code patterns. Like [exrex](https://pypi.org/project/exrex/), a string matching the regex is generated and then executed as P-Code. In loop mode, the regex is re-expanded each iteration, creating evolving, stochastic patterns.

| Syntax | Meaning |
| - | - |
| (REGEX) | Generate a random string matching `REGEX` |
| a\|b | Alternation: choose `a` or `b` |
| [abc] | Character class: choose one of `a`, `b`, `c` |
| [a-z] | Character range |
| . | Any P-Code symbol (~^N[=#) |
| {n} | Repeat exactly `n` times |
| {n,m} | Repeat `n` to `m` times |
| ? | Optional (0 or 1 times) |
| \* | Repeat 0 to 16 times |
| \+ | Repeat 1 to 16 times |
| \d | Digit [0-9] |
| \\\[ | Literal `[` (escape) |

Random wave type selection (sine or triangle, changes each loop)
```
441([~^])
```

Random rhythm pattern (8 random sine/rest events)
```
441([~=]{8})
```

Random frequency selection
```
(441|882|1323)<<<~>>>
```

Generate random 3-digit frequency
```
(\d{3})~~~~~
```

Any P-Code symbol (dot)
```
441(.{16})
```

Stochastic melody (random frequency + random wave type)
```
(220|330|440|550|660)([~^]{2})==
```

Regex can also generate `< >` brackets, which are then expanded.
```
(<<<|<<<<)441~(>>>|>>>>)
```

### Self-Modification

P-Code can rewrite its own source while playing. The running code is called the **genome**. Each loop the genome mutates, and the next generation sounds.

This works because any string is valid P-Code. In an ordinary language a mutated program breaks immediately; in P-Code it always makes a sound. Mutation is always safe, so it can serve as a substrate for evolution.

Mutation applies to the compact genome, but the **number** of mutations is counted in the expanded phenotype. So bracket nesting is the mutation rate.

```
441~!          1 mutation per generation
441~<!>        2 per generation
441~<<<!>>>    8 per generation
```

`&` inserts the current genome at its own position. The inserted copy has its `&` stripped, so the recursion bottoms out at one level.

```
441~&      →  441~441~
<44~&>     →  44~44~44~44~44~44~
```

| Symbol | Meaning |
| - | - |
| `!` | Point mutation: replace one symbol with another **of the same class** |
| `$` | Duplication: copy a run of 1–4 symbols and insert it |
| `%` | Deletion: remove one symbol |

Point mutation is class-preserving. Waveforms mutate to waveforms, digits to digits, operators to operators, brackets to brackets. Rhythm survives while pitch and timbre drift.

```
441<~=!>  →  461<^=!>  →  461<[=!>  →  465>[=!>  →  034>[=!>
```

Unclassified characters (letters, punctuation) drift toward the waveform class, so text turns into music.

```
Hello!  →  H=ll=!  →  =~ll=!  →  =~lN=!  →  =~=^=!
```

`$` grows faster than `%` shrinks, so lineages tend to elaborate rather than collapse.

```
441~=$  →  44141~=$  →  4414141~=$  →  44141414141~=$
```

The mutation operators themselves are never written by point mutation: the machinery is inherited, not spontaneously generated. Without this rule a stray `%` appears and erases the genome within a few generations. Deletion can still remove the mutator, though — and then the lineage stops mutating and the pattern freezes.

### Replication

`:` spawns a copy of the genome as a new, concurrently playing voice. Replication is imperfect: every child carries exactly one copying error, so `:` alone is enough to found a diverging population.

```
441~~=:
```

This fills up to `PCode.maxVoices` (8 by default) with slightly different variants and then holds.

```
[ 0] 441~~=:
[ 1] 441~~=:
[ 2] 441~~^:
[ 3] 481~~=:
[ 4] 491~~=:
```

At carrying capacity a birth simply fails, so the population settles and stays listenable. With `PCode.turnover = true` the oldest voice retires to make room instead, and lineages churn without bound — within seconds nothing resembles the original.

Add `!` to keep a settled population drifting.

```
441<~=!:>
```

### Interpreter Modification

Interpreter state is rebuilt from the class defaults at the start of every generation and rewritten by the code as it runs, so a genome's sound depends on nothing but the genome.

`_` reads the register as **steps per second**.

```
4_441~        250 ms steps
30_441~       33.3 ms (the default)
120_441~      8.3 ms
441~~~ 8_441~~~     fast, then slow
```

Each voice keeps its own tempo, so layering gives polyrhythm.

`;` reads the register as amplitude, clipped to 0–1.

```
0.1;441~ 0.8;441~
```

Both read the **single frequency register** and then hand it back, so a directive costs a tempo or a level, never the pitch that was already there.

```
441~0.5;~     both ~ sound at 441 Hz; the second one at amp 0.5
0.5;441~~     the same result written the other way
```

`?XY` makes symbol `X` behave as symbol `Y` for the rest of the generation.

```
441~~ ?~N 441~~      sine, then sawtooth
?~[ ?[~ 441~[        swap ~ and [
```

Point mutation never produces `_`, `;`, `?`, or any of `& ! $ % :`. These are unclassified, so they can be lost but never spontaneously created: the machinery is inherited, not invented.

### Sample Code

Rhythmic patterns with a combination of repetition and mute
```
<200N==<<<=50^==><<=800~>2000[>>=*==>>>
```

I'm going to code what looks like a formula.
```
<<<<100+100=200~>>>
```

No matter what code you write, it's not an error.
```
Hello, world!
```

A code of silence.
```
@<<<<<<<<<<=>>>>>>@
```

I can also shoot a distress signal (SOS).
```
<<[[==[[==[[==[[[[[[==[[[[[[==[[[[[[==[[==[[==[[========>>
```
---

P-Code is not an error, no matter what code you write. Don't be afraid to write the chords (by hand) and let us hear some amazing sounds that are beyond our imagination.