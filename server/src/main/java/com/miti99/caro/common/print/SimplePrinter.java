package com.miti99.caro.common.print;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class SimplePrinter {

	private final static DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

	public static void printNotice(String msg) {
		System.out.println(msg);
	}

	public static void serverLog(String msg) {
		System.out.println(FORMAT.format(LocalDateTime.now()) + "-> " + msg);
	}
}
