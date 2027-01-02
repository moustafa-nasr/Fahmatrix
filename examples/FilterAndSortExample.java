import static com.fahmatrix.Filter.col;

import java.util.Arrays;

import com.fahmatrix.DataFrame;
import com.fahmatrix.Filter;
import com.fahmatrix.SortKey;

/**
 * Filters and sorts rows, and handles missing values.
 */
public class FilterAndSortExample {
    /*
     * javac -cp build/libs/fahmatrix-0.1.6.jar examples/FilterAndSortExample.java
     * java -cp build/libs/fahmatrix-0.1.6.jar:examples FilterAndSortExample
     * (on Windows use ; instead of : between the paths)
     */

    public static void main(String[] args) {
        DataFrame df = new DataFrame();
        df.addColumn("name", Arrays.asList("Alice", "Bob", "Charlie", "Dina"));
        df.addColumn("age", Arrays.asList(25, 41, null, 35));
        df.addColumn("city", Arrays.asList("Cairo", "Giza", "Cairo", "Cairo"));

        System.out.println(df.schema());

        Filter filter = col("age").gte(30).or(col("city").eq("Giza"));
        System.out.println(filter);
        df.filter(filter).print();

        df.sortBy(SortKey.asc("city"), SortKey.desc("age")).print();
        df.fillNulls("age", 0).print();
        df.dropNulls().print();
    }
}
