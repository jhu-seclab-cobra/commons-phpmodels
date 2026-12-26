# Tokenizer transition table construction

## Problem

Given a validated [Tokenizer language](glossary/glossary-vocabulary.md#tokenizer-language) declaration, construct a table with one destination for every [Tokenizer state](glossary/glossary-vocabulary.md#tokenizer-state) and byte, following [Reading One Byte](model-tokenizer.md#reading-one-byte).

## Steps

1. Fold ASCII uppercase letters in each word to lowercase. Give the Start State the number 0.
2. Take the unread state with the lowest number and allocate its row.
3. For each byte from 0 through 255, inspect the rules of the declared state in order. Stop at the first applicable rule under [Reading One Byte](model-tokenizer.md#reading-one-byte), or select the model's fallback when no rule applies.
4. Compose the destination: the declared state of that rule or fallback, the kept word, the spelling with the ASCII-folded byte and the embedded state, each as the model states. A destination without a number gets the next one. Store the number in the cell.
5. Repeat steps 2 to 4 until every numbered state has a row.
6. Reject the declaration when no row represents one of its declared states, or when two rows have one name.

## Invariants

- Every row represents a state that some text reaches from the Start State.
- Each filled cell records the destination of the earliest applicable rule or the fallback when no rule applies.
- A prefix can be both a complete word and the beginning of a longer word.

## Termination

A state is one of the declared states with at most one kept word, one prefix of a word and one embedded state. Each part has finitely many values, so finitely many states get a number, and each gets one row of 256 cells.

## Complexity

Let P count rows, R be the largest rule count per state, W the largest word count in one set, E the depth of embedded languages plus one, and L the maximum length of a word or name, at least one. Assume constant-time byte membership and expected constant hash table probes, with up to O(L) time for string operations.

The table takes O(256PE(R + WL)) expected time, since each language of a state reads the byte and compares a spelling with every word of the tracked set. It has 256P cells, and the state names take O(PEL) space.
