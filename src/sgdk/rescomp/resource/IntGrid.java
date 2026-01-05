package sgdk.rescomp.resource;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import sgdk.rescomp.Resource;

public class IntGrid extends sgdk.rescomp.Resource {
  private String id;
  private ArrayList<Integer> data;
  private Boolean is2D;
  private int width;

  public IntGrid(String id, ArrayList<Integer> data, int width, boolean is2D) {
    this.id = id;
    this.data = data;
    this.width = width;
    this.is2D = is2D;
    super(id);
  }

  @Override
  public void out(ByteArrayOutputStream outB, StringBuilder outS, StringBuilder outH) throws IOException {
    if (is2D) {
      // 2D array output
      int height = data.size() / width;

      if (outH != null) {
        // Header: extern declaration and dimensions
        outH.append("#define " + id.toUpperCase() + "_WIDTH " + width + "\n");
        outH.append("#define " + id.toUpperCase() + "_HEIGHT " + height + "\n");
        outH.append("extern const u8 " + id + "[" + height + "][" + width + "];\n");
      }

      if (outS != null) {
        // Assembly: output data as rows
        outS.append("    .global " + id + "\n");
        outS.append("    .align 2\n");
        outS.append(id + ":\n");
        for (int row = 0; row < height; row++) {
          for (int col = 0; col < width; col++) {
            int index = row * width + col;
            outS.append("    dc.b    " + data.get(index) + "\n");
          }
        }
      }
    } else {
      // 1D array output
      if (outH != null) {
        // Header: extern declaration and length constant
        outH.append("#define " + id.toUpperCase() + "_LENGTH " + data.size() + "\n");
        outH.append("extern const u8 " + id + "[" + data.size() + "];\n");
      }

      if (outS != null) {
        // Assembly: actual data output
        outS.append("    .global " + id + "\n");
        outS.append("    .align 2\n");
        outS.append(id + ":\n");
        for (Integer value : data) {
          outS.append("    dc.b    " + value + "\n");
        }
      }
    }
  }

  public int totalSize() {
    return 0;
  }

  public int shallowSize() {
    return 0;
  }

  public boolean internalEquals(Object obj) {
    return false;
  }

  @Override
  public int internalHashCode() {
    return id.hashCode();
  }

  @Override
  public List<Bin> getInternalBinResources() {
    return new ArrayList<>(); // No binary resources, data is output directly
  }
}
