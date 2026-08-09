package com.stockadvisor.realtimeworker.indicator;

/** stock-advisor(TS)의 DailyBar와 대응되는 값. date는 yyyyMMdd. */
public record Bar(String date, double open, double high, double low, double close, long volume) {
}
