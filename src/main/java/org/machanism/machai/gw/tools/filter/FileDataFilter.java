package org.machanism.machai.gw.tools.filter;

public interface FileDataFilter {

    String getFilterName();

    String filter(String text);
}