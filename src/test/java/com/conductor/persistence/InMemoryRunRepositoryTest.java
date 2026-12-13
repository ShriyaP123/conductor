package com.conductor.persistence;

class InMemoryRunRepositoryTest extends RunRepositoryContract {
    @Override
    protected RunRepository repo() { return new InMemoryRunRepository(); }
}
