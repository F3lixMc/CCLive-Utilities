package net.felix.utilities.Overall.itemviewer.filtermenu;

import java.util.List;

public class FilterOption {
    final String label;
    final List<String> tokens;
    final RowInputType inputType;
    int x;
    int y;
    int width;
    int height;
    int chipWidth;
    int itemFieldX;
    int itemFieldW;
    int operatorX;
    int operatorW;
    int countFieldX;
    int countFieldW;
    int pickerButtonX = -1;
    int pickerButtonW;
    int clearButtonX = -1;
    int clearButtonW;

    FilterOption(String label, List<String> tokens, RowInputType inputType) {
        this.label = label;
        this.tokens = tokens;
        this.inputType = inputType;
    }
}
