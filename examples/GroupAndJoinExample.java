import static com.fahmatrix.Aggregation.count;
import static com.fahmatrix.Aggregation.mean;
import static com.fahmatrix.Aggregation.sum;

import java.util.Arrays;

import com.fahmatrix.DataFrame;
import com.fahmatrix.JoinType;
import com.fahmatrix.SortOrder;

/**
 * Joins two tables and calculates values per group.
 */
public class GroupAndJoinExample {
    /*
     * javac -cp build/libs/fahmatrix-0.2.0.jar examples/GroupAndJoinExample.java
     * java -cp build/libs/fahmatrix-0.2.0.jar:examples GroupAndJoinExample
     * (on Windows use ; instead of : between the paths)
     */

    public static void main(String[] args) {
        DataFrame customers = new DataFrame();
        customers.addColumn("id", Arrays.asList(1, 2, 3));
        customers.addColumn("city", Arrays.asList("Cairo", "Giza", "Cairo"));

        DataFrame orders = new DataFrame();
        orders.addColumn("customer_id", Arrays.asList(1, 1, 2, 3, 9));
        orders.addColumn("price", Arrays.asList(10.5, 20, 5, 30, 1));

        DataFrame joined = orders.join(customers.renameColumn("id", "customer_id"), JoinType.LEFT, "customer_id");
        joined.print();

        joined.groupBy("city")
                .agg(sum("price"), mean("price").as("average"), count())
                .sortBy("sum_price", SortOrder.DESC)
                .print();
    }
}
