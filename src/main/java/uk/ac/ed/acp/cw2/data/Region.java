package uk.ac.ed.acp.cw2.data;

import com.fasterxml.jackson.annotation.JsonIgnore;
import uk.ac.ed.acp.cw2.service.GeometryService;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Represents a rectangular region defined by a name and a list of vertices.
 * <p>
 * Each region is represented as a polygon through an ordered list of {@link LngLat}
 * objects that define its boundary coordinates.
 * </p>
 *
 * @param name the name of the region (e.g., "Lothian")
 * @param vertices   a list of {@link LngLat} objects defining the polygon vertices
 */
public record Region(String name, List<LngLat> vertices) {

    /**
     * Computes a point that lies outside the polygonal region. (needed for ray casting)
     * <p>
     * The method finds the minimum longitude and latitude values among all vertices
     * and then subtracts 1 from each to generate a point
     * </p>
     *
     * @return a {@link LngLat} located outside the region
     */
    @JsonIgnore
    public LngLat getOutsidePoint(){
        return new LngLat(minLng() - 1, minLat() - 1);
    }
    @JsonIgnore
    public Region expand() {
        double offset = -0.00015;

        // Work on a simple open polygon (remove closing vertex if any)
        List<LngLat> rectangle = new ArrayList<>(vertices);
        rectangle.remove(rectangle.size() - 1);

        int n = rectangle.size();
        List<LngLat> expanded = new ArrayList<>();

        for (int i = 0; i < n; i++) {
            LngLat prev = rectangle.get((i - 1 + n) % n);
            LngLat curr = rectangle.get(i);
            LngLat next = rectangle.get((i + 1) % n);

            // Edge vectors
            double v1x = curr.lng() - prev.lng();
            double v1y = curr.lat() - prev.lat();
            double v2x = next.lng() - curr.lng();
            double v2y = next.lat() - curr.lat();

            // Normalize edges
            double len1 = Math.sqrt(v1x * v1x + v1y * v1y);
            double len2 = Math.sqrt(v2x * v2x + v2y * v2y);
            v1x /= len1; v1y /= len1;
            v2x /= len2; v2y /= len2;

            // Outward normal of each edge (rotate left: (x,y)->(-y,x))
            double n1x = -v1y;
            double n1y =  v1x;
            double n2x = -v2y;
            double n2y =  v2x;

            // Average the normals to get the corner bisector
            double nx = n1x + n2x;
            double ny = n1y + n2y;

            // Normalize
            double lenN = Math.sqrt(nx * nx + ny * ny);
            nx /= lenN;
            ny /= lenN;

            // Apply the fixed outward offset
            double newLng = curr.lng() + nx * offset;
            double newLat = curr.lat() + ny * offset;

            expanded.add(new LngLat(newLng, newLat));
        }

        expanded.add(expanded.get(0));
        return new Region(name + "_expanded", expanded);
    }

    private double minLng(){return vertices.stream().mapToDouble(LngLat::lng).min().orElseThrow();}
    private double maxLng(){return vertices.stream().mapToDouble(LngLat::lng).max().orElseThrow();}
    private double minLat(){return vertices.stream().mapToDouble(LngLat::lat).min().orElseThrow();}
    private double maxLat(){return vertices.stream().mapToDouble(LngLat::lat).max().orElseThrow();}


}