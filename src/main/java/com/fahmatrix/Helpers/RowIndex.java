package com.fahmatrix.Helpers;

import java.util.AbstractList;
import java.util.List;
import java.util.RandomAccess;

/**
 * Numbered row labels such as "0", "1" ... that are created on demand, because
 * storing them can take more memory than the data.
 */
public final class RowIndex extends AbstractList<String> implements RandomAccess {

    private final String prefix;
    private final int size;
    private final int[] numbers; // null when the labels are 0, 1, 2 ...

    /**
     * Labels from already selected numbers.
     */
    private RowIndex(String prefix, int size, int[] numbers) {
        this.prefix = prefix;
        this.size = size;
        this.numbers = numbers;
    }

    /**
     * Labels for all rows, starting from 0
     * <br>
     * 
     * @param prefix text before the number, can be empty
     * @param size   number of rows
     * @return the labels
     */
    public static List<String> range(String prefix, int size) {
        return new RowIndex(prefix, size, null);
    }

    /**
     * Labels of the rows at the given positions
     * <br>
     * 
     * @param positions row positions
     * @return the original labels of these rows
     */
    public List<String> select(int[] positions) {
        int[] selected = new int[positions.length];
        for (int i = 0; i < positions.length; i++) {
            selected[i] = numberAt(positions[i]);
        }
        return new RowIndex(prefix, selected.length, selected);
    }

    /**
     * Number of the label at a position.
     */
    private int numberAt(int position) {
        if (position < 0 || position >= size) {
            throw new IndexOutOfBoundsException("Row " + position + " is out of bounds, size is " + size);
        }
        return numbers == null ? position : numbers[position];
    }

    @Override
    public String get(int position) {
        return prefix + numberAt(position);
    }

    @Override
    public int size() {
        return size;
    }

    @Override
    public int indexOf(Object label) {
        if (numbers != null) {
            return super.indexOf(label);
        }
        if (!(label instanceof String text) || !text.startsWith(prefix)) {
            return -1;
        }
        try {
            int number = Integer.parseInt(text.substring(prefix.length()));
            // Rejects other spellings of the number, such as "01"
            return number >= 0 && number < size && get(number).equals(text) ? number : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * Compares the values like any other list, it is equal to a list of the same labels.
     */
    @Override
    public boolean equals(Object other) {
        return super.equals(other);
    }

    /**
     * Hash code of the values, as required by equals.
     */
    @Override
    public int hashCode() {
        return super.hashCode();
    }

    /**
     * Checks if finding a label is fast, without going through all of them
     * <br>
     * 
     * @return true if the labels are 0, 1, 2 ...
     */
    public boolean isRange() {
        return numbers == null;
    }
}
