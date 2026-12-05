# SPPlagiarise: A tool for generating semantics-preserving variants of Java source code.

SPPlagiarise is a proof-of-concept tool for generating semantics-preserving clones of Java source code. It is designed to apply semantics-preserving obfuscations of complexity which can be considered to be performed by a novice programmer attempting to obfuscate plagiarism.
A selection of 18 obfuscations may be randomly applied to a project.

The design of the application heavily relies upon dependency injection and contexts, and hence integrates CDI (Weld) to manage dependencies.

It served as a tool for a research project, and has no support. Every copy is compiled before it is kept, and tests check that each obfuscation keeps what small programs do, but a copy is not proven to behave as its original.

### Running SPPlagiarise

It needs JDK 25. Running SPPlagiarise on any application first requires a configuration file. An example is provided in the 'example' directory: source files go in its 'src' directory, and any .jar dependencies in its 'lib' directory.

    ./gradlew :runner:installDist
    runner/build/install/runner/bin/runner example/config.json

Or `./gradlew :runner:run`, which uses the example. Variants of the input project are placed in numbered sub-directories of the output directory, i.e. out/0, out/1, ..., out/n-1, each with an `analytics.json` of how many times each obfuscation was applied.

The exit code is 0 if every copy was generated, 1 if some could not be, and 2 if none could be attempted, such as when the configuration is wrong or the input does not compile.

### Configuration

Paths are relative to the configuration file.

| Field | Meaning |
|---|---|
| `input` | The folder of the sources. They have to compile. |
| `output` | Where copies go. It is emptied first, so it may not hold files that SPPlagiarise did not make, nor contain or be inside the input or the configuration. |
| `libs` | A folder of .jar files the input needs. It may be missing. |
| `copies` | How many copies to generate. |
| `seed` | Makes copies the same each time. Each copy is seeded by itself, so copy 3 is the same whether 4 or 40 are generated. A time is used if it is missing. |
| `extreme` | Apply each chosen obfuscation wherever it can be, rather than at random places. |
| `randomWeight` | From 0 to 100, how likely each obfuscation and each place is to be chosen. |
| `l1` to `l5` | Which levels of obfuscation may be chosen from, as below. |
| `filters` | Optional. Names obfuscations to apply, by class name, rather than choosing among levels. |
| `synonyms` | Optional. `online` (the default) asks [Datamuse](https://www.datamuse.com/api/) for synonyms of the words of identifiers, so sends them there. `cached` only uses those already in the cache. |
| `verify` | Optional, true by default. Compile each copy, and generate it again, up to 10 times, if it does not compile. |

The levels are:

1. Renaming identifiers to synonyms of their words, or to random words.
2. `DeclarationTypeNameQualifierDequalifierFilter`, `ReplaceStaticFieldWithStaticImportFilter`, `ReplaceStaticMethodWithStaticImportFilter`.
3. `ChangeAccessModifiersFilter`, `MoveKnownFieldAssignmentToInitialiserFilter`, `DeclareRedundantConstantsFilter`, `SynchroniserObfuscatorFilter`, `VariableDeclarationAssignDefaultValueFilter`, `StandardiseVariableDeclarationsAtMethodStartFilter`, `RearrangeMemberDeclarationsFilter`.
4. `BlockExtractor`, which moves blocks into methods of their own.
5. `CombinedAssignmentExpanderFilter`, `ForToWhileLoopFilter`, `IncDecExpanderFilter`, `SwitchToIfFilter`, `ReplaceConstantWithVariableFilter`, `AddBracketsToExpressionFilter`.

An obfuscation is not applied where it could change what the program does, such as to a `for` loop that continues, a switch that falls through, a block that assigns a local variable, or methods of a program with threads. So some programs get few changes of a kind.

Synonyms are cached in `db.blob` in the working directory, or in the file that `-Dspplagiarise.cache` names. `-Dspplagiarise.debug` prints why a copy could not be generated. Both can be given in `JAVA_OPTS`.

### Limits

- Source up to Java 25 is read, including records, switch expressions and type patterns. Patterns in cases, and those other than of a type, are not supported.
- The components of records keep their names.
- A copy that compiles may still not behave as the original. Tests cover each obfuscation on small programs, and each program with all of them at once, but not every combination.

### Tests

    ./gradlew build

The tests generate copies of small programs, compile and run them on a few inputs, and compare what they print and their exit code with the original's. `-Pcases=name,name` runs only those cases, and `-Pdebug` prints why a copy could not be generated.

### Extending SPPlagiarise

SPPlagiarise is designed with a pipe-and-filter architecture. Each 'filter' literally applies a single obfuscation to the source code. New obfuscations can be applied by creating a new DSTObfuscationFilter subclass, implementing the obfuscation logic, and configuring the DSTObfuscationFilterFactory class to inject a new instance of the filter. Cases of it go in `runner/src/test/kotlin/spplagiarise/Programs.kt`.
