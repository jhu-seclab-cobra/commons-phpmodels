# PHP Models — Tokenizer Algorithms

## Algorithm: Transition Table Construction

### Problem

Given a validated [Tokenizer language](glossary/glossary-vocabulary.md#tokenizer-language) declaration, construct a table with one destination for every [Tokenizer state](glossary/glossary-vocabulary.md#tokenizer-state) and byte, following [Reading One Byte](model-tokenizer.md#reading-one-byte).

### Steps

1. Fold ASCII uppercase letters in each word to lowercase. Give the Start State the number 0.
2. Take the unread state with the lowest number and allocate its row.
3. For each byte from 0 through 255, inspect the rules of the declared state in order. Stop at the first applicable rule under [Reading One Byte](model-tokenizer.md#reading-one-byte), or select the model's fallback when no rule applies.
4. Compose the destination: the declared state of that rule or fallback, the kept word, the spelling with the ASCII-folded byte, the mode and the embedded state, each as the model states. A destination without a number gets the next one. Store the number in the cell.
5. Repeat steps 2 to 4 until every numbered state has a row.
6. Reject the declaration when no row represents one of its declared states or modes, or when two rows have one name.

### Invariants

- Every row represents a state that some text reaches from the Start State.
- Each filled cell records the destination of the earliest applicable rule or the fallback when no rule applies.
- A prefix can be both a complete word and the beginning of a longer word.

### Termination

A state is one of the declared states with at most one kept word, one prefix of a word, one mode and one embedded state. Each part has finitely many values, so finitely many states get a number, and each gets one row of 256 cells.

### Complexity

Let P count rows, R be the largest rule count per state, W the largest word count in one set, E the depth of embedded languages plus one, and L the maximum length of a word or name, at least one. Assume constant-time byte membership and expected constant hash table probes, with up to O(L) time for string operations.

The table takes O(256PE(R + WL)) expected time, since each language of a state reads the byte and compares a spelling with every word of the tracked set. It has 256P cells, and the state names take O(PEL) space.

## Algorithm: Reading From a Set of States

### Problem

Given a set of Tokenizer states and a text, find the set of the states in which the text ends when it starts in one of them. A text after output that is not known can start in every state, so reading it once for each state costs the text length times the number of states.

### Steps

This is the subset construction of a deterministic automaton from a nondeterministic one, applied to the transition table and built only where a text needs it.

1. Look up the given set among the sets known so far, or add it with an empty row of 256 cells.
2. For each byte of the text, read the cell of that byte in the row of the current set.
3. When the cell is empty, collect the destination of each member on that byte, look up or add the collected set as in step 1, and store it in the cell.
4. The set in the cell is the current set for the next byte. After the last byte, it is the result.

### Invariants

- After each byte, the current set holds exactly the states that the bytes read so far lead to from a member of the given set.
- Two known sets have different members.

### Termination

The text is finite, and step 3 visits each of the at most P members once.

### Complexity

A byte whose cell is filled takes O(1) time. Filling a cell takes O(P) time, once per known set and byte value, so a text of n bytes that fills c cells takes O(n + cP) time. With K known sets, the rows and members take O(K(256 + P)) space. K can reach 2^P for a language built for it. A byte takes each member to one destination, so a set reached by a byte has at most as many members as the set before it.
