package cl.duocuc.compromisos.model;

public enum TipoMonto {

    TOTAL("Monto total de la deuda") {
        @Override
        public int[] repartir(int monto, int cuotas) {
            int[] montos = new int[cuotas];
            int base = monto / cuotas;
            for (int i = 0; i < cuotas; i++) {
                montos[i] = base;
            }
            montos[cuotas - 1] += monto - base * cuotas;
            return montos;
        }
    },
    POR_CUOTA("Monto de cada cuota") {
        @Override
        public int[] repartir(int monto, int cuotas) {
            int[] montos = new int[cuotas];
            for (int i = 0; i < cuotas; i++) {
                montos[i] = monto;
            }
            return montos;
        }
    };

    private final String etiqueta;

    TipoMonto(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }

    public abstract int[] repartir(int monto, int cuotas);
}
