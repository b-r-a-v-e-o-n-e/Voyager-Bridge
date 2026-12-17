package bg.voyager.bridge;
public final class TextEditTest {
    private static void test(String old, boolean hint,int start,int end,String added,String result,int cursor) {
        TextEdit v=TextEdit.insert(old,hint,start,end,added);
        if (!result.equals(v.text)||v.cursor!=cursor)
            throw new AssertionError(v.text+" / "+v.cursor);
    }
    public static void main(String[] args) {
        test("placeholder",true,0,0,"0012","0012",4);
        test(null,false,-1,-1,"0012","0012",4);
        test("abcd",false,2,2,"XY","abXYcd",4);
        test("abcd",false,3,1,"XY","aXYd",3);
        test("abc",false,-1,-1,"123","abc123",6);
        test("abc",false,2,3,"003\n","ab003\n",6);
        System.out.println("Legacy text insertion: OK");
    }
}
