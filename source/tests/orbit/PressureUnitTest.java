import vn.tx8.home.PressureUnit;

/** Host checks for canonical-kPa conversion and absent/invalid values. */
public final class PressureUnitTest {
    private static int checks;
    private static void eq(Object actual,Object expected){checks++;if(!expected.equals(actual))throw new AssertionError(actual+" != "+expected);}
    public static void main(String[] args){
        eq(PressureUnit.KPA.value(240d),"240 kPa");eq(PressureUnit.BAR.value(240d),"2.40 bar");eq(PressureUnit.PSI.value(240d),"34.8 psi");
        eq(PressureUnit.BAR.number(100d),"1.00");eq(PressureUnit.PSI.number(100d),"14.5");eq(PressureUnit.KPA.number(0d),"0");
        for(PressureUnit unit:PressureUnit.values())for(Double value:new Double[]{null,-1d,Double.NaN,Double.POSITIVE_INFINITY,Double.NEGATIVE_INFINITY})eq(unit.number(value),"—");
        eq(PressureUnit.from("bar"),PressureUnit.BAR);eq(PressureUnit.from("psi"),PressureUnit.PSI);eq(PressureUnit.from("broken"),PressureUnit.KPA);eq(PressureUnit.from(null),PressureUnit.KPA);
        System.out.println("PRESSURE_PASS "+checks+" conversion checks");
    }
}
