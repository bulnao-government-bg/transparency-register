package bg.bulnao.trbg.m07.port.in;

import bg.bulnao.trbg.m07.domain.DatasetDescriptor;

import java.util.List;

/** Каталог на наборите от отворени данни, предоставяни от системата (чл. 41г ЗДОИ). */
public interface ListOpenDatasets {

    List<DatasetDescriptor> catalog();
}
