import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Currency;
import java.util.FormatProcessor;
import java.util.Locale;

void printLocale(Locale l) {
    var bd = new BigDecimal(1_234_567_89).divide(BigDecimal.TEN.multiply(BigDecimal.TEN));
    var fmt = FormatProcessor.create(l);
    System.out.println(fmt."Locale is %s\{l}, lang %s\{l.getLanguage()}, country %s\{l.getCountry()}, formatting a number yields %,.2f\{bd}");
}

void main() {
    var c = getClass();
    var p = c.getPackage();
    var de = Locale.GERMAN;
    var at = Locale.forLanguageTag("de-AT");
    var ch = Locale.forLanguageTag("de-CH");
    var us = Locale.US;
    var uk = Locale.UK;
    var fmt = FormatProcessor.create(at);
    var bd = new BigDecimal("1234567.89");
    var eur = Currency.getInstance(at);
    var nf = NumberFormat.getInstance(at);
    System.out.println(fmt."""
                    Class: "\{c.getName()}", package: "\{p.getName()}", \
                    %4d\{c.getAnnotations().length} class annotations, \
                    \{p.getAnnotations().length} package annotations...
                    The amount %,.2f\{bd} is \{eur.getDisplayName()} \{nf.format(bd)}, \
                    The amount %,.2f\{bd} is \{eur.getDisplayName()} \{NumberFormat.getInstance(de).format(bd)}, \
                    \{at.getDisplayName()}, de = \{de.getDisplayName()}, \{de.getCountry()}
                    """);
    printLocale(de);
    printLocale(at);
    printLocale(ch);
    printLocale(us);
    printLocale(uk);

}